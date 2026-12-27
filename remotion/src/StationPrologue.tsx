import React from 'react';
import {AbsoluteFill, Img, staticFile} from 'remotion';
import {ramp} from './Cinema';

export const StationPrologue: React.FC<{seconds: number}> = ({seconds: t}) => {
  const fusion = ramp(t, 7, 11.6);
  const escape = ramp(t, 13.5, 18.2);
  const storm = ramp(t, 18.2, 22);
  const layer = (image: string, opacity: number, scale: number) => (
    <Img src={staticFile(`station/${image}.png`)} style={{position: 'absolute', width: '100%', height: '100%',
      objectFit: 'cover', imageRendering: 'pixelated', transform: `scale(${scale})`, opacity}}/>
  );
  const sprite = (image: string, y: number, size: number, opacity: number, angle = 0) => (
    <Img src={staticFile(image)} style={{position: 'absolute', top: y, left: 960, width: size,
      imageRendering: 'pixelated', transform: `translate(-50%,-50%) rotate(${angle}deg)`, opacity}}/>
  );
  return <AbsoluteFill style={{background: '#10131b'}}>
    {layer('sky', 1, 1 + t * .004)}
    {layer('storm_horizon', storm, 1.03)}
    {layer('works', 1 - escape * .6, 1 + t * .009)}
    {sprite('station/parcel.png', 588, 310 + t * 6, 1 - ramp(t, 6, 8))}
    {sprite('gear_heart_damaged.png', 516, 220 + 162 * fusion + 9 * Math.sin(t * 6), ramp(t, 6, 8) * (1 - escape))}
    {sprite('station/spark.png', 516 - 610 * escape, 280 - 215 * escape, ramp(t, 12, 13.7), t * 93)}
  </AbsoluteFill>;
};
