import React from 'react';
import {Audio} from '@remotion/media';
import {
	AbsoluteFill,
	Sequence,
	interpolate,
	staticFile,
	useCurrentFrame,
	useVideoConfig,
} from 'remotion';
import voiceoverData from './data/voiceover.json';
import {BasicCaptions} from './basic-captions';
import {ChapterWorld, type ChapterId} from './SceneWorld';

type ChapterCardProps = {
	readonly chapterId: ChapterId;
	readonly number: string;
	readonly eyebrow: string;
	readonly title: string;
	readonly accent: string;
	readonly preview?: boolean;
};

type VoiceoverLine = {
	readonly id: string;
	readonly text: string;
	readonly audioFile: string;
	readonly startFrame: number;
	readonly durationFrames: number;
	readonly durationMs: number;
};

const voiceover = voiceoverData as VoiceoverLine[];

const ChapterCard: React.FC<ChapterCardProps> = ({
	chapterId,
	number,
	eyebrow,
	title,
	accent,
	preview = false,
}) => {
	const frame = useCurrentFrame();
	const {fps} = useVideoConfig();
	const opacity = interpolate(frame, [0, 18, 870, 900], [0, 1, 1, 0.85], {
		extrapolateLeft: 'clamp',
		extrapolateRight: 'clamp',
	});
	const titleTranslate = interpolate(frame, [0, 24], [24, 0], {
		extrapolateLeft: 'clamp',
		extrapolateRight: 'clamp',
	});
	const seconds = Math.min(30, Math.floor(frame / fps) + 1);
	const progress = interpolate(frame, [0, 900], [0, 1920], {
		extrapolateLeft: 'clamp',
		extrapolateRight: 'clamp',
	});

	return (
		<AbsoluteFill style={{pointerEvents: 'none', opacity}}>
			<div style={{position: 'absolute', left: 118, top: 92, maxWidth: 790}}>
				<div
					style={{
						color: accent,
						fontFamily: 'Arial, PingFang SC, sans-serif',
						fontSize: 22,
						fontWeight: 700,
						letterSpacing: 5,
						marginBottom: 22,
						textTransform: 'uppercase',
					}}
				>
					{number} / 12&nbsp;&nbsp; · &nbsp;&nbsp;{eyebrow}
				</div>
				<div
					style={{
						color: '#f7f8fa',
						fontFamily: 'PingFang SC, Microsoft YaHei, sans-serif',
						fontSize: 62,
						fontWeight: 720,
						letterSpacing: 1.2,
						lineHeight: 1.18,
						textShadow: '0 4px 30px rgba(0,0,0,0.48)',
						translate: `0px ${titleTranslate}px`,
					}}
				>
					{title}
				</div>
				<div
					style={{
						width: 124,
						height: 4,
						marginTop: 27,
						background: accent,
						boxShadow: `0 0 20px ${accent}`,
					}}
				/>
			</div>

			<div
				style={{
					position: 'absolute',
					right: 116,
					top: 102,
					color: 'rgba(229,239,248,0.68)',
					fontFamily: 'Arial, sans-serif',
					fontSize: 20,
					fontWeight: 600,
					letterSpacing: 5,
				}}
			>
				D I M E N S I O N W O R K S
			</div>

			{chapterId === 'molten' ? (
				<div
					style={{
						position: 'absolute',
						right: 122,
						bottom: 340,
						color: '#ffe0b5',
						fontFamily: 'Arial, PingFang SC, sans-serif',
						fontSize: 28,
						fontWeight: 650,
						letterSpacing: 1,
						textShadow: '0 2px 14px #a94821',
					}}
				>
					露天暴露&nbsp; {String(seconds).padStart(2, '0')}s&nbsp; / &nbsp;30s
				</div>
			) : null}

			{chapterId === 'caves' ? (
				<div
					style={{
						position: 'absolute',
						right: 116,
						bottom: 340,
						border: '1px solid rgba(118,238,193,0.56)',
						background: 'rgba(3,15,16,0.72)',
						color: '#b9f4d8',
						fontFamily: 'PingFang SC, Microsoft YaHei, sans-serif',
						fontSize: 22,
						fontWeight: 600,
						padding: '15px 22px',
					}}
				>
					渊海：已开放&nbsp; · &nbsp;其他洞穴工厂：开发预览
				</div>
			) : null}

			{preview ? (
				<div
					style={{
						position: 'absolute',
						right: 116,
						top: 153,
						border: '1px solid rgba(197,169,255,0.5)',
						background: 'rgba(14,8,29,0.7)',
						color: '#d6c7ff',
						fontFamily: 'PingFang SC, Microsoft YaHei, sans-serif',
						fontSize: 18,
						fontWeight: 600,
						padding: '10px 16px',
					}}
				>
					概念预演 · 不代表全部内容已开放
				</div>
			) : null}

			<div
				style={{
					position: 'absolute',
					left: 0,
					bottom: 0,
					width: progress,
					height: 3,
					background: accent,
					boxShadow: `0 0 12px ${accent}`,
				}}
			/>
		</AbsoluteFill>
	);
};

const VoiceAndCaptions: React.FC = () => {
	const {fps} = useVideoConfig();
	return (
		<>
			{voiceover.map((line) => (
				<Sequence
					key={line.id}
					name={`配音 · ${line.id}`}
					from={line.startFrame}
					durationInFrames={line.durationFrames}
					premountFor={fps}
				>
					<Audio
						src={staticFile(line.audioFile)}
						volume={0.98}
						premountFor={fps}
					/>
					<BasicCaptions
						name={`字幕 · ${line.id}`}
						width={1500}
						captions={[
							{
								text: line.text,
								startMs: 0,
								endMs: line.durationMs,
								timestampMs: null,
								confidence: null,
							},
						]}
						style={{
							position: 'absolute',
							left: '50%',
							bottom: 90,
							translate: '-50% 0px',
						}}
					/>
				</Sequence>
			))}
		</>
	);
};

export const MainVideo: React.FC = () => {
	const {fps} = useVideoConfig();
	return (
		<AbsoluteFill
			style={{
				backgroundColor: '#02040a'
			}}
		>
			<Sequence name="01 · 一个世界，许多生产现场" from={0} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="world" />
				<ChapterCard chapterId="world" number="01" eyebrow="DIMENSIONWORKS / 维度工序" title="一个世界，许多生产现场" accent="#49d9f5" />
			</Sequence>
			<Sequence name="02 · 资源进入生产" from={30 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="resources" />
				<ChapterCard chapterId="resources" number="02" eyebrow="采集 · 培育 · 化学 · 回收" title="资源进入生产" accent="#9ce65f" />
			</Sequence>
			<Sequence name="03 · 动力连接工序" from={60 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="create" />
				<ChapterCard chapterId="create" number="03" eyebrow="CREATE × MEKANISM" title="动力连接工序" accent="#f7a34b" />
			</Sequence>
			<Sequence name="04 · 把产线组织起来" from={90 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="factory" />
				<ChapterCard chapterId="factory" number="04" eyebrow="输入 · 加工 · 输出" title="把产线组织起来" accent="#55c5ec" />
			</Sequence>
			<Sequence name="05 · 转速有边界，规模有选择" from={120 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="rpm" />
				<ChapterCard chapterId="rpm" number="05" eyebrow="RPM LIMIT / 工业额度" title="转速有边界，规模有选择" accent="#ff6a73" />
			</Sequence>
			<Sequence name="06 · 物流让系统可读" from={150 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="network" />
				<ChapterCard chapterId="network" number="06" eyebrow="AE2 网络与自动化" title="物流让系统可读" accent="#6c9cff" />
			</Sequence>
			<Sequence name="07 · 材料也会变化" from={180 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="molten" />
				<ChapterCard chapterId="molten" number="07" eyebrow="熔融金属 · 露天结晶" title="材料也会变化" accent="#ff8a36" />
			</Sequence>
			<Sequence name="08 · 洞穴生态持续生长" from={210 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="caves" />
				<ChapterCard chapterId="caves" number="08" eyebrow="已开放与开发预览" title="洞穴生态持续生长" accent="#5be0b0" />
			</Sequence>
			<Sequence name="09 · 维度不是一次性目的地" from={240 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="dimensions" />
				<ChapterCard chapterId="dimensions" number="09" eyebrow="长期生产职责" title="维度不是一次性目的地" accent="#a985ff" preview />
			</Sequence>
			<Sequence name="10 · 打包、选址、发运" from={270 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="dispatch" />
				<ChapterCard chapterId="dispatch" number="10" eyebrow="跨维度传输终端" title="打包、选址、发运" accent="#ffc45e" />
			</Sequence>
			<Sequence name="11 · 让产线随成长扩展" from={300 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="heart" />
				<ChapterCard chapterId="heart" number="11" eyebrow="齿轮之心 · 七阶段工业额度" title="让产线随成长扩展" accent="#ff5575" />
			</Sequence>
			<Sequence name="12 · 把世界接入同一套工序" from={330 * fps} durationInFrames={30 * fps} premountFor={fps}>
				<ChapterWorld chapterId="finale" />
				<ChapterCard chapterId="finale" number="12" eyebrow="DIMENSIONWORKS" title="把世界接入同一套工序" accent="#80d8ff" />
			</Sequence>

			<Audio src={staticFile('audio/dimensionworks-score.wav')} volume={0.46} premountFor={fps} />
			<VoiceAndCaptions />
		</AbsoluteFill>
	);
};
