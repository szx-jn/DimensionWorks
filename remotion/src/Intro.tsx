import React from "react";
import {AbsoluteFill, Audio, Img, Sequence, staticFile, useCurrentFrame, useVideoConfig} from "remotion";
import {Caption, Landscape, palette, ramp, Scene} from "./Cinema";
import {MoltenChemistry} from "./Mechanisms";
import {DirectPower, NetworkPower} from "./PowerScenes";
import {MemoryOverview} from "./MemoryOverview";
import {StationPrologue} from "./StationPrologue";

const Heart: React.FC<{damaged?: boolean; size?: number; opacity?: number; scale?: number}> = ({damaged = true, size = 210, opacity = 1, scale = 1}) => <Img src={staticFile(damaged ? "gear_heart_damaged.png" : "gear_heart_normal.png")} style={{width: size, height: size, objectFit: "contain", imageRendering: "pixelated", opacity, scale: String(scale), filter: "drop-shadow(0 0 26px #cf786344)"}}/>;

const Opening: React.FC = () => {
  const t = useCurrentFrame() / useVideoConfig().fps;
  return <Scene duration={24} label="零号中继站">
    <StationPrologue seconds={t}/>
    <Caption start={1.2} end={5.6}>零号中继站，末班货件尚未签收。</Caption>
    <Caption start={6.5} end={12.6}>指尖碰到封带，齿轮之心便融入了你的胸口。</Caption>
    <Caption start={13} end={17.6}>一道金紫色的光，挣脱了齿轮之心。</Caption>
    <Caption start={18.4} end={23.6}>它消失在天际的那一刻，风暴降临。</Caption>
  </Scene>;
};

const Awakening: React.FC = () => {
  const t = useCurrentFrame() / useVideoConfig().fps;
  const panel = ramp(t, .8, 1.5);
  const effects = ramp(t, 2.3, 3.3);
  return <Scene duration={9} label="余音">
    <Landscape time={t * .2}/>
    <AbsoluteFill style={{background: "#102126", opacity: panel * .6}}/>
    <div style={{position: "absolute", left: 960 - effects * 350, top: 460, translate: "-50% -50%", width: 660 - effects * 100, height: 380, opacity: panel, border: "1px solid #b4b7a461", background: "linear-gradient(135deg,#1c3037ee,#13242bf5)", padding: "46px 50px", display: "flex", alignItems: "center", gap: 35, boxShadow: "0 30px 100px #09141877"}}>
      <div style={{border: "2px solid #9d9980", padding: 13, background: "#354443"}}><Heart size={170}/></div>
      <div><div style={{color: palette.muted, letterSpacing: 6, fontSize: 18, marginBottom: 19}}>饰品</div><div style={{fontSize: 36, letterSpacing: 5}}>齿轮之心</div><div style={{fontSize: 23, color: "#d59b85", marginTop: 23}}>破损 · 无法取下</div><div style={{fontSize: 19, color: palette.muted, marginTop: 20}}>微弱的搏动仍在继续。</div></div>
    </div>
    <div style={{position: "absolute", left: 1035, top: 245, width: 560, opacity: effects}}>
      <div style={{fontSize: 24, letterSpacing: 5, color: palette.paper, marginBottom: 22}}>心脏仍在影响着你</div>
      {[
        {name: "交互距离 +3", detail: "更远地触及方块与实体", symbol: "↗", color: palette.teal},
        {name: "急迫 II", detail: "挖掘速度提升", symbol: "⛏", color: "#dac77a"},
        {name: "夜视 I", detail: "在黑暗中看清世界", symbol: "☾", color: "#a4b9db"},
      ].map((effect, i) => <div key={effect.name} style={{display: "flex", gap: 22, alignItems: "center", padding: "15px 20px", marginBottom: 12, background: "#152a31ed", border: `1px solid ${effect.color}55`, opacity: ramp(t, 2.7 + i * .32, 3.1 + i * .32), translate: `${(1 - ramp(t, 2.7 + i * .32, 3.1 + i * .32)) * 24}px 0`}}>
        <div style={{width: 52, textAlign: "center", fontSize: 38, color: effect.color}}>{effect.symbol}</div>
        <div><div style={{fontSize: 27, color: effect.color}}>{effect.name}</div><div style={{fontSize: 19, marginTop: 6, color: palette.muted}}>{effect.detail}</div></div>
      </div>)}
    </div>
    <AbsoluteFill style={{background: "#080f12", opacity: (1 - ramp(t, 0, 1.3)) * .95}}/>
    <Caption start={.35} end={4.5}>风暴过去，胸口还留着第二道心跳。</Caption>
    <Caption start={4.6} end={8.6}>站里的水车，依旧在转。</Caption>
  </Scene>;
};

const ReturnToWorld: React.FC = () => {
  const t = useCurrentFrame() / useVideoConfig().fps;
  const reveal = ramp(t, .2, 1.4);
  return <Scene duration={2} label="" background="#1b3438">
    <Landscape time={t * .3}/>
    <AbsoluteFill style={{background: "#102026", opacity: .75 * (1 - reveal)}}/>
    <div style={{position: "absolute", left: 960, top: 520 + reveal * 200, translate: "-50% -50%", opacity: 1 - reveal, scale: String(1 + Math.sin(t * Math.PI * 2) * .018)}}><Heart size={220}/></div>
    <div style={{position: "absolute", top: 180, left: 960, width: 1, height: 190, background: "linear-gradient(transparent,#d4dfbd66,transparent)", opacity: reveal}}/>
  </Scene>;
};

const EndTitle: React.FC = () => {
  const t = useCurrentFrame() / useVideoConfig().fps;
  const enter = ramp(t, .15, .8);
  return <Scene duration={3} label="">
    <div style={{position: "absolute", inset: 0, display: "flex", alignItems: "center", justifyContent: "center", flexDirection: "column", opacity: enter, translate: `0 ${(1 - enter) * 14}px`}}>
      <Heart size={145}/>
      <div style={{fontSize: 84, letterSpacing: 21, marginTop: 40, fontWeight: 600}}>维度工序</div>
      <div style={{height: 1, width: 490 * enter, background: "linear-gradient(90deg,transparent,#cba47d,transparent)", margin: "30px 0 24px"}}/>
      <div style={{fontFamily: "Georgia,serif", fontSize: 25, letterSpacing: 11, color: "#c2b49b"}}>零号中继站</div>
    </div>
  </Scene>;
};

const Soundscape: React.FC = () => <Audio src={staticFile("audio/intro-soundscape.wav")} volume={.24}/>;

const Voiceover: React.FC = () => {
  const {fps} = useVideoConfig();
  return <Audio src={staticFile("audio/voiceover/voiceover-track.wav")} volume={frame => frame < 33 * fps ? 0 : .95}/>;
};

export const Intro: React.FC = () => {
  const {fps} = useVideoConfig();
  return <AbsoluteFill style={{background: "#090f13"}}>
    <Soundscape/>
    <Voiceover/>
    <Sequence name="末班货件" durationInFrames={24 * fps}><Opening/></Sequence>
    <Sequence name="融合后的余音" from={24 * fps} durationInFrames={9 * fps} premountFor={fps}><Awakening/></Sequence>
    <Sequence name="创造马达与机械供能" from={33 * fps} durationInFrames={6 * fps} premountFor={fps}><DirectPower/></Sequence>
    <Sequence name="应用机动三条支路" from={39 * fps} durationInFrames={16 * fps} premountFor={fps}><NetworkPower/></Sequence>
    <Sequence name="DDR驱动器与30张内存卡" from={55 * fps} durationInFrames={15 * fps} premountFor={fps}><MemoryOverview/></Sequence>
    <Sequence name="熔融金属与空气" from={70 * fps} durationInFrames={15 * fps} premountFor={fps}><MoltenChemistry/></Sequence>
    <Sequence name="回到世界" from={85 * fps} durationInFrames={2 * fps} premountFor={fps}><ReturnToWorld/></Sequence>
    <Sequence name="维度工序" from={87 * fps} durationInFrames={3 * fps} premountFor={fps}><EndTitle/></Sequence>
  </AbsoluteFill>;
};
