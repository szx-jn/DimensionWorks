from __future__ import annotations

import argparse
import json
import math
import os
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
COSYVOICE_ROOT = ROOT / ".tools" / "CosyVoice"
PYTHON_ENV = ROOT / ".venv-tts" / "bin" / "python"
MODEL_ID = "FunAudioLLM/CosyVoice-300M-SFT"
MODEL_DIR = Path.home() / "Library" / "Caches" / "dimensionworks-promo" / "CosyVoice-300M-SFT"
SOURCE_SCRIPT = ROOT / "src" / "data" / "script.json"
OUTPUT_DIR = ROOT / "public" / "audio" / "voice"
TIMELINE_FILE = ROOT / "src" / "data" / "voiceover.json"
SRT_FILE = ROOT / "public" / "DimensionWorks-zh-CN.srt"
FPS = 30
CHAPTER_SECONDS = 30
GAP_MS = 260


def srt_time(milliseconds: int) -> str:
    hours, remainder = divmod(milliseconds, 3_600_000)
    minutes, remainder = divmod(remainder, 60_000)
    seconds, millis = divmod(remainder, 1_000)
    return f"{hours:02}:{minutes:02}:{seconds:02},{millis:03}"


def load_model():
    sys.path.insert(0, str(COSYVOICE_ROOT))
    sys.path.insert(0, str(COSYVOICE_ROOT / "third_party" / "Matcha-TTS"))
    from cosyvoice.cli.cosyvoice import CosyVoice
    from huggingface_hub import snapshot_download

    MODEL_DIR.parent.mkdir(parents=True, exist_ok=True)
    if not (MODEL_DIR / "cosyvoice.yaml").exists():
        print(f"Downloading {MODEL_ID} to {MODEL_DIR}", flush=True)
        snapshot_download(
            repo_id=MODEL_ID,
            local_dir=str(MODEL_DIR),
            max_workers=4,
        )
    print("Loading the local CosyVoice model…", flush=True)
    model = CosyVoice(str(MODEL_DIR), load_jit=False, load_trt=False, fp16=False)
    available_speakers = model.list_available_spks()
    print(f"Available speakers: {', '.join(available_speakers)}", flush=True)
    return model


def main() -> None:
    global MODEL_DIR

    parser = argparse.ArgumentParser()
    parser.add_argument("--model-dir", type=Path, default=MODEL_DIR)
    parser.add_argument("--speed", type=float, default=1.06)
    args = parser.parse_args()

    MODEL_DIR = args.model_dir.expanduser().resolve()

    import numpy as np
    import soundfile as sf
    import torch

    script = json.loads(SOURCE_SCRIPT.read_text(encoding="utf-8"))
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    torch.set_num_threads(min(8, os.cpu_count() or 4))
    model = load_model()
    speaker = script.get("speaker", "中文女")
    if speaker not in model.list_available_spks():
        raise RuntimeError(f"Voice {speaker!r} is missing from the downloaded SFT model")
    entries: list[dict] = []
    subtitles: list[str] = []
    global_line_number = 0

    for chapter_index, chapter in enumerate(script["chapters"]):
        chapter_cursor_ms = 0
        chapter_start_ms = chapter_index * CHAPTER_SECONDS * 1_000

        for line_index, text in enumerate(chapter["lines"]):
            global_line_number += 1
            print(
                f"Synthesizing {global_line_number:02d}: {text}",
                flush=True,
            )
            with torch.inference_mode():
                chunks = list(
                    model.inference_sft(
                        text,
                        speaker,
                        stream=False,
                        speed=args.speed,
                        text_frontend=True,
                    )
                )
            if not chunks:
                raise RuntimeError(f"CosyVoice produced no audio for line {global_line_number}")
            waveform = torch.cat([chunk["tts_speech"] for chunk in chunks], dim=-1)
            audio = waveform.squeeze().detach().cpu().numpy().astype(np.float32)
            if audio.ndim != 1 or audio.size == 0:
                raise RuntimeError(f"Invalid audio shape for line {global_line_number}: {audio.shape}")
            peak = float(np.max(np.abs(audio)))
            if peak > 1.0:
                audio = audio / peak * 0.98

            sample_rate = int(model.sample_rate)
            duration_ms = math.ceil(audio.size * 1_000 / sample_rate)
            if duration_ms < 450:
                raise RuntimeError(f"Unexpectedly short voice line {global_line_number}")
            filename = f"voice-{global_line_number:02d}.wav"
            sf.write(OUTPUT_DIR / filename, audio, sample_rate, subtype="PCM_16")

            start_ms = chapter_start_ms + chapter_cursor_ms
            end_ms = start_ms + duration_ms
            start_frame = round(start_ms * FPS / 1_000)
            duration_frames = math.ceil(duration_ms * FPS / 1_000)
            entry = {
                "id": f"{chapter['id']}-{line_index + 1}",
                "chapterId": chapter["id"],
                "text": text,
                "audioFile": f"audio/voice/{filename}",
                "startMs": start_ms,
                "endMs": end_ms,
                "durationMs": duration_ms,
                "startFrame": start_frame,
                "durationFrames": duration_frames,
            }
            entries.append(entry)
            subtitles.append(
                "\n".join(
                    [
                        str(global_line_number),
                        f"{srt_time(start_ms)} --> {srt_time(end_ms)}",
                        text,
                    ]
                )
            )
            chapter_cursor_ms += duration_ms + GAP_MS

        if chapter_cursor_ms > CHAPTER_SECONDS * 1_000 - 1_000:
            raise RuntimeError(
                f"Speech in chapter {chapter['id']} needs "
                f"{chapter_cursor_ms / 1000:.1f}s including pauses; "
                f"the chapter is only {CHAPTER_SECONDS}s."
            )

    TIMELINE_FILE.write_text(
        json.dumps(entries, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    SRT_FILE.write_text("\n\n".join(subtitles) + "\n", encoding="utf-8")
    print(
        f"Wrote {len(entries)} aligned voice lines, timeline JSON, and SRT. "
        f"Last subtitle ends at {entries[-1]['endMs'] / 1000:.2f}s.",
        flush=True,
    )


if __name__ == "__main__":
    main()
