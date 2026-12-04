from __future__ import annotations

import math
import wave
from pathlib import Path

import numpy as np


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "public" / "audio" / "dimensionworks-score.wav"
SAMPLE_RATE = 24_000
DURATION_SECONDS = 360
CHUNK_SECONDS = 10
CHORDS = [
    (55.0, 82.41, 110.0, 164.81),
    (43.65, 65.41, 87.31, 130.81),
    (65.41, 98.0, 130.81, 196.0),
    (49.0, 73.42, 98.0, 146.83),
    (55.0, 82.41, 110.0, 164.81),
    (58.27, 87.31, 116.54, 174.61),
    (43.65, 65.41, 87.31, 130.81),
    (49.0, 73.42, 98.0, 146.83),
]


def smooth_envelope(position: np.ndarray, fade_in: float, fade_out: float) -> np.ndarray:
    return np.minimum(
        1.0,
        np.minimum(
            np.clip(position / fade_in, 0.0, 1.0),
            np.clip((1.0 - position) / fade_out, 0.0, 1.0),
        ),
    )


def render_chunk(start_seconds: float, frame_count: int, rng: np.random.Generator) -> np.ndarray:
    time = start_seconds + np.arange(frame_count, dtype=np.float32) / SAMPLE_RATE
    bed = np.zeros(frame_count, dtype=np.float32)

    first_chord = int(start_seconds // 15)
    last_chord = int((start_seconds + frame_count / SAMPLE_RATE) // 15)
    for chord_index in range(first_chord, last_chord + 1):
        chord_start = chord_index * 15.0
        chord_end = chord_start + 15.0
        mask = (time >= chord_start) & (time < chord_end)
        if not np.any(mask):
            continue
        local = time[mask]
        position = (local - chord_start) / 15.0
        envelope = smooth_envelope(position, 0.12, 0.12)
        chord = CHORDS[chord_index % len(CHORDS)]
        for note_index, frequency in enumerate(chord):
            tone = np.sin(2.0 * math.pi * frequency * local)
            overtone = np.sin(2.0 * math.pi * frequency * 2.003 * local)
            bed[mask] += envelope * (0.024 / (1 + note_index * 0.3)) * (
                tone + 0.13 * overtone
            )

    beat_phase = (time * 0.8) % 1.0
    heartbeat = np.exp(-beat_phase * 9.0) * np.sin(2.0 * math.pi * 52.0 * time)
    bed += heartbeat.astype(np.float32) * 0.045

    step_phase = (time * 1.6) % 1.0
    step_index = np.floor(time * 1.6).astype(np.int64)
    frequencies = np.take(np.array([220.0, 261.63, 329.63, 392.0]), step_index % 4)
    pluck = np.exp(-step_phase * 5.2) * np.sin(2.0 * math.pi * frequencies * time)
    bed += pluck.astype(np.float32) * 0.026

    bell_events = np.arange(
        math.floor(start_seconds / 7.5),
        math.ceil((start_seconds + frame_count / SAMPLE_RATE) / 7.5),
        dtype=np.float32,
    ) * 7.5
    for event in bell_events:
        relative = time - event
        active = relative >= 0
        if np.any(active):
            bell = np.exp(-relative[active] * 1.8) * np.sin(
                2.0 * math.pi * 783.99 * relative[active]
            )
            bed[active] += bell.astype(np.float32) * 0.011

    # Very quiet, deterministic air texture keeps the score from sounding synthetic.
    air = rng.standard_normal(frame_count).astype(np.float32)
    air[1:] = air[1:] * 0.12 + air[:-1] * 0.88
    bed += air * 0.0014

    fade_in = np.clip(time / 4.0, 0.0, 1.0)
    fade_out = np.clip((DURATION_SECONDS - time) / 5.0, 0.0, 1.0)
    bed *= np.minimum(fade_in, fade_out)
    return bed


def main() -> None:
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    rng = np.random.default_rng(20261129)
    total_frames = SAMPLE_RATE * DURATION_SECONDS
    frames_per_chunk = SAMPLE_RATE * CHUNK_SECONDS
    with wave.open(str(OUTPUT), "wb") as audio_file:
        audio_file.setnchannels(1)
        audio_file.setsampwidth(2)
        audio_file.setframerate(SAMPLE_RATE)
        for start_frame in range(0, total_frames, frames_per_chunk):
            frame_count = min(frames_per_chunk, total_frames - start_frame)
            chunk = render_chunk(start_frame / SAMPLE_RATE, frame_count, rng)
            peak = float(np.max(np.abs(chunk)))
            if peak > 0.56:
                chunk *= 0.56 / peak
            pcm = np.clip(chunk, -1.0, 1.0)
            pcm = (pcm * 32767.0).astype("<i2")
            audio_file.writeframesraw(pcm.tobytes())
    print(f"Wrote 360-second original score: {OUTPUT}")


if __name__ == "__main__":
    main()
