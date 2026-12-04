import React from 'react';
import {Composition, Folder} from 'remotion';
import {ChapterWorld} from './SceneWorld';
import {MainVideo} from './MainVideo';

export const RemotionRoot: React.FC = () => {
	return (
		<>
			<Composition
				id="DimensionWorksPromo"
				component={MainVideo}
				durationInFrames={10800}
				fps={30}
				width={1920}
				height={1080}
			/>
			<Folder name="Chapter-Previews">
				<Composition
					id="Chapter-01-World"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'world'}}
				/>
				<Composition
					id="Chapter-02-Resources"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'resources'}}
				/>
				<Composition
					id="Chapter-03-Create"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'create'}}
				/>
				<Composition
					id="Chapter-04-Factory"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'factory'}}
				/>
				<Composition
					id="Chapter-05-RPM"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'rpm'}}
				/>
				<Composition
					id="Chapter-06-Network"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'network'}}
				/>
				<Composition
					id="Chapter-07-Molten"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'molten'}}
				/>
				<Composition
					id="Chapter-08-Caves"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'caves'}}
				/>
				<Composition
					id="Chapter-09-Dimensions"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'dimensions'}}
				/>
				<Composition
					id="Chapter-10-Dispatch"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'dispatch'}}
				/>
				<Composition
					id="Chapter-11-Gear-Heart"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'heart'}}
				/>
				<Composition
					id="Chapter-12-Finale"
					component={ChapterWorld}
					durationInFrames={900}
					fps={30}
					width={1920}
					height={1080}
					defaultProps={{chapterId: 'finale'}}
				/>
			</Folder>
		</>
	);
};
