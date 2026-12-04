import React from 'react';
import {MinecraftChapterWorld, type ChapterId} from './MinecraftBlocks';

export type {ChapterId};

export const ChapterWorld: React.FC<{chapterId: ChapterId}> = ({chapterId}) => (
	<MinecraftChapterWorld chapterId={chapterId} />
);
