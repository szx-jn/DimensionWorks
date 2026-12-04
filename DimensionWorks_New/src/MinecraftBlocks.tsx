import React, {useLayoutEffect, useMemo, useRef} from 'react';
import {ThreeCanvas} from '@remotion/three';
import {useLoader, useThree} from '@react-three/fiber';
import {
	BoxGeometry,
	DoubleSide,
	MeshBasicMaterial,
	MeshStandardMaterial,
	NearestFilter,
	Object3D,
	PlaneGeometry,
	SRGBColorSpace,
	TextureLoader,
	type PerspectiveCamera as PerspectiveCameraType,
} from 'three';
import {staticFile, useCurrentFrame, useVideoConfig} from 'remotion';

export type ChapterId =
	| 'world'
	| 'resources'
	| 'create'
	| 'factory'
	| 'rpm'
	| 'network'
	| 'molten'
	| 'caves'
	| 'dimensions'
	| 'dispatch'
	| 'heart'
	| 'finale';

type BlockType =
	| 'grass'
	| 'stone'
	| 'cobble'
	| 'dirt'
	| 'coalOre'
	| 'ironOre'
	| 'copperOre'
	| 'redstoneOre'
	| 'rawIron'
	| 'rawCopper'
	| 'copper'
	| 'amethyst'
	| 'stoneBrick'
	| 'planks'
	| 'log'
	| 'leaves'
	| 'farmland'
	| 'glass'
	| 'obsidian'
	| 'netherBrick'
	| 'blackstone'
	| 'endStone'
	| 'purpur'
	| 'sandstone'
	| 'glowstone'
	| 'lamp'
	| 'lampOn'
	| 'createCasing'
	| 'createGearbox'
	| 'createCog'
	| 'createBelt'
	| 'createPress'
	| 'createDepot'
	| 'mekCrusher'
	| 'mekEnrichment'
	| 'mekFactory'
	| 'ae2Controller'
	| 'ae2Drive'
	| 'ae2Assembler'
	| 'dwTerminal'
	| 'dwMemory1'
	| 'dwMemory3'
	| 'dwMemory5'
	| 'dwCrystallizedSteel';

type BlockCell = {
	readonly type: BlockType;
	readonly position: readonly [number, number, number];
	readonly rotationY?: number;
};

type FacePaths = readonly [string, string, string, string, string, string];

const atlas = (path: string) => `assets/block-atlas/${path}.png`;

const sameFaces = (path: string): FacePaths => [path, path, path, path, path, path];

const faces = ({
	side,
	right,
	left,
	top,
	bottom,
	front,
	back,
}: {
	readonly side: string;
	readonly right?: string;
	readonly left?: string;
	readonly top?: string;
	readonly bottom?: string;
	readonly front?: string;
	readonly back?: string;
}): FacePaths => [
	right ?? side,
	left ?? side,
	top ?? side,
	bottom ?? side,
	front ?? side,
	back ?? side,
];

const minecraft = 'minecraft/textures/block';
const create = 'create/textures/block';
const mekanism = 'mekanism/textures/block';
const ae2 = 'ae2/textures/block';
const dwTransfer = 'dimensionworks_transfer/textures/block';
const dwMekStress = 'dimensionworks_mek_stress/textures/block';
const dwCave = 'dimensionworks_cave_factory/textures/block';

const textures: Record<BlockType, FacePaths> = {
	grass: faces({
		side: atlas(`${minecraft}/grass_block_side`),
		top: atlas(`${minecraft}/grass_block_top`),
		bottom: atlas(`${minecraft}/dirt`),
	}),
	stone: sameFaces(atlas(`${minecraft}/stone`)),
	cobble: sameFaces(atlas(`${minecraft}/cobblestone`)),
	dirt: sameFaces(atlas(`${minecraft}/dirt`)),
	coalOre: sameFaces(atlas(`${minecraft}/coal_ore`)),
	ironOre: sameFaces(atlas(`${minecraft}/iron_ore`)),
	copperOre: sameFaces(atlas(`${minecraft}/copper_ore`)),
	redstoneOre: sameFaces(atlas(`${minecraft}/redstone_ore`)),
	rawIron: sameFaces(atlas(`${minecraft}/raw_iron_block`)),
	rawCopper: sameFaces(atlas(`${minecraft}/raw_copper_block`)),
	copper: sameFaces(atlas(`${minecraft}/copper_block`)),
	amethyst: sameFaces(atlas(`${minecraft}/amethyst_block`)),
	stoneBrick: sameFaces(atlas(`${minecraft}/stone_bricks`)),
	planks: sameFaces(atlas(`${minecraft}/oak_planks`)),
	log: faces({
		side: atlas(`${minecraft}/oak_log`),
		top: atlas(`${minecraft}/oak_log`),
		bottom: atlas(`${minecraft}/oak_log`),
	}),
	leaves: sameFaces(atlas(`${minecraft}/oak_leaves`)),
	farmland: faces({
		side: atlas(`${minecraft}/dirt`),
		top: atlas(`${minecraft}/farmland`),
		bottom: atlas(`${minecraft}/dirt`),
	}),
	glass: sameFaces(atlas(`${minecraft}/glass`)),
	obsidian: sameFaces(atlas(`${minecraft}/obsidian`)),
	netherBrick: sameFaces(atlas(`${minecraft}/nether_bricks`)),
	blackstone: sameFaces(atlas(`${minecraft}/blackstone`)),
	endStone: sameFaces(atlas(`${minecraft}/end_stone`)),
	purpur: sameFaces(atlas(`${minecraft}/purpur_block`)),
	sandstone: sameFaces(atlas(`${minecraft}/sandstone`)),
	glowstone: sameFaces(atlas(`${minecraft}/glowstone`)),
	lamp: sameFaces(atlas(`${minecraft}/redstone_lamp`)),
	lampOn: sameFaces(atlas(`${minecraft}/redstone_lamp_on`)),
	createCasing: sameFaces(atlas(`${create}/andesite_casing`)),
	createGearbox: faces({
		side: atlas(`${create}/gearbox`),
		top: atlas(`${create}/gearbox_top`),
		bottom: atlas(`${create}/andesite_casing`),
	}),
	createCog: sameFaces(atlas(`${create}/cogwheel`)),
	createBelt: faces({
		side: atlas(`${create}/belt`),
		top: atlas(`${create}/belt_scroll`),
		bottom: atlas(`${create}/belt/andesite_belt_casing`),
	}),
	createPress: faces({
		side: atlas(`${create}/mechanical_press_side`),
		top: atlas(`${create}/mechanical_press_top`),
		bottom: atlas(`${create}/mechanical_press_bottom`),
	}),
	createDepot: faces({
		side: atlas(`${create}/depot_side`),
		top: atlas(`${create}/andesite_casing`),
		bottom: atlas(`${create}/andesite_casing`),
	}),
	mekCrusher: faces({
		side: atlas(`${mekanism}/crusher/side_active`),
		top: atlas(`${mekanism}/crusher/top`),
		bottom: atlas(`${mekanism}/crusher/bottom`),
		front: atlas(`${mekanism}/crusher/front_active`),
		back: atlas(`${mekanism}/crusher/back`),
	}),
	mekEnrichment: faces({
		side: atlas(`${mekanism}/enrichment_chamber/right`),
		right: atlas(`${mekanism}/enrichment_chamber/right`),
		left: atlas(`${mekanism}/enrichment_chamber/left`),
		top: atlas(`${mekanism}/enrichment_chamber/top`),
		bottom: atlas(`${mekanism}/enrichment_chamber/bottom`),
		front: atlas(`${mekanism}/enrichment_chamber/front_active`),
		back: atlas(`${mekanism}/enrichment_chamber/back`),
	}),
	mekFactory: faces({
		side: atlas(`${mekanism}/factory/smelting/smelting_factory_side`),
		top: atlas(`${mekanism}/factory/smelting/smelting_factory_top`),
		bottom: atlas(`${mekanism}/factory/smelting/smelting_factory_bottom`),
		front: atlas(`${mekanism}/factory/smelting/smelting_factory_front_active`),
	}),
	ae2Controller: sameFaces(atlas(`${ae2}/controller_powered`)),
	ae2Drive: faces({
		side: atlas(`${ae2}/drive/drive_inside`),
		top: atlas(`${ae2}/drive/drive_inside_top`),
		bottom: atlas(`${ae2}/drive/drive_inside_bottom`),
		front: atlas(`${ae2}/drive/drive_front`),
		back: atlas(`${ae2}/drive/drive_inside`),
	}),
	ae2Assembler: sameFaces(atlas(`${ae2}/molecular_assembler`)),
	dwTerminal: faces({
		side: atlas(`${dwTransfer}/dispatch_terminal_side`),
		top: atlas(`${dwTransfer}/dispatch_terminal_top`),
		bottom: atlas(`${dwTransfer}/dispatch_terminal_bottom`),
		front: atlas(`${dwTransfer}/dispatch_terminal`),
	}),
	dwMemory1: faces({
		side: atlas(`${dwMekStress}/memory_drive_ddr1_side`),
		top: atlas(`${dwMekStress}/memory_drive_ddr1_top`),
		bottom: atlas(`${dwMekStress}/memory_drive_ddr1_bottom`),
		front: atlas(`${dwMekStress}/memory_drive_ddr1_front`),
		back: atlas(`${dwMekStress}/memory_drive_ddr1`),
	}),
	dwMemory3: faces({
		side: atlas(`${dwMekStress}/memory_drive_ddr3_side`),
		top: atlas(`${dwMekStress}/memory_drive_ddr3_top`),
		bottom: atlas(`${dwMekStress}/memory_drive_ddr3_bottom`),
		front: atlas(`${dwMekStress}/memory_drive_ddr3_front`),
		back: atlas(`${dwMekStress}/memory_drive_ddr3`),
	}),
	dwMemory5: faces({
		side: atlas(`${dwMekStress}/memory_drive_ddr5_side`),
		top: atlas(`${dwMekStress}/memory_drive_ddr5_top`),
		bottom: atlas(`${dwMekStress}/memory_drive_ddr5_bottom`),
		front: atlas(`${dwMekStress}/memory_drive_ddr5_front`),
		back: atlas(`${dwMekStress}/memory_drive_ddr5`),
	}),
	dwCrystallizedSteel: faces({
		side: atlas(`${dwCave}/crystallized_molten_steel_flow`),
		top: atlas(`${dwCave}/crystallized_molten_steel_still`),
		bottom: atlas(`${dwCave}/crystallized_molten_steel_still`),
	}),
};

const put = (
	cells: BlockCell[],
	type: BlockType,
	x: number,
	y: number,
	z: number,
	rotationY = 0,
) => cells.push({type, position: [x, y, z], rotationY});

const cuboid = (
	cells: BlockCell[],
	type: BlockType,
	from: readonly [number, number, number],
	to: readonly [number, number, number],
) => {
	for (let x = from[0]; x <= to[0]; x++) {
		for (let y = from[1]; y <= to[1]; y++) {
			for (let z = from[2]; z <= to[2]; z++) put(cells, type, x, y, z);
		}
	}
};

const floor = (cells: BlockCell[], pattern: readonly BlockType[] = ['stoneBrick']) => {
	for (let x = -8; x <= 8; x++) {
		for (let z = -4; z <= 3; z++) {
			const type = pattern[(x + z + pattern.length * 10) % pattern.length];
			put(cells, type, x, -3, z);
		}
	}
};

const machineBase = (
	cells: BlockCell[],
	x: number,
	z: number,
	machine: BlockType,
	facing = 0,
) => {
	put(cells, 'createCasing', x, -2, z);
	put(cells, machine, x, -1, z, facing);
};

const tree = (cells: BlockCell[], x: number, z: number) => {
	put(cells, 'log', x, -2, z);
	put(cells, 'log', x, -1, z);
	cuboid(cells, 'leaves', [x - 1, 0, z - 1], [x + 1, 1, z + 1]);
	put(cells, 'leaves', x, 2, z);
};

const addPortalFrame = (cells: BlockCell[], x: number, y: number, z: number) => {
	for (let offsetY = 0; offsetY < 5; offsetY++) {
		put(cells, 'obsidian', x - 2, y + offsetY, z);
		put(cells, 'obsidian', x + 2, y + offsetY, z);
	}
	for (let offsetX = -1; offsetX <= 1; offsetX++) {
		put(cells, 'obsidian', x + offsetX, y, z);
		put(cells, 'obsidian', x + offsetX, y + 4, z);
	}
};

const resourceField = (cells: BlockCell[]) => {
	for (let x = -8; x <= -2; x++) {
		const top = -1 + ((x + 8) % 3);
		for (let y = -3; y <= top; y++) {
			for (let z = -3; z <= 1; z++) {
				put(cells, y === top ? 'grass' : y > -3 ? 'stone' : 'dirt', x, y, z);
			}
		}
	}
	put(cells, 'coalOre', -7, -1, 2);
	put(cells, 'ironOre', -5, -2, 2);
	put(cells, 'copperOre', -4, -1, 2);
	put(cells, 'redstoneOre', -3, -2, 2);
	put(cells, 'rawIron', -6, -2, 2);
	put(cells, 'rawCopper', -2, -2, 2);

	for (let x = 3; x <= 7; x++) {
		for (let z = -2; z <= 1; z++) put(cells, 'farmland', x, -2, z);
	}
	put(cells, 'glass', 2, -2, 0);
	put(cells, 'glass', 2, -2, 1);
	machineBase(cells, 6, 2, 'mekEnrichment');
};

const createWorkshop = (cells: BlockCell[]) => {
	floor(cells, ['stoneBrick', 'cobble']);
	for (let x = -6; x <= 6; x++) {
		put(cells, 'createCasing', x, -2, 1);
		put(cells, 'createBelt', x, -1, 1);
	}
	for (const x of [-5, -3, -1, 1, 3, 5]) {
		put(cells, 'createGearbox', x, 0, -1, x * 0.08);
	}
	put(cells, 'createPress', 0, 0, 1);
	put(cells, 'createDepot', 0, -1, 0);
	put(cells, 'planks', -4, -2, -1);
	put(cells, 'planks', 4, -2, -1);
	put(cells, 'planks', -4, -1, -1);
	put(cells, 'planks', 4, -1, -1);
};

const factoryLine = (cells: BlockCell[]) => {
	floor(cells, ['stoneBrick', 'blackstone']);
	for (let x = -7; x <= 7; x++) {
		put(cells, 'createCasing', x, -2, 1);
		put(cells, 'createBelt', x, -1, 1);
	}
	machineBase(cells, -5, -1, 'mekCrusher');
	machineBase(cells, -2, -1, 'mekEnrichment');
	machineBase(cells, 1, -1, 'mekFactory');
	machineBase(cells, 4, -1, 'ae2Assembler');
	machineBase(cells, 7, -1, 'ae2Drive');
	for (let x = -5; x <= 7; x += 3) put(cells, 'glass', x, 1, -1);
};

const networkRoom = (cells: BlockCell[]) => {
	floor(cells, ['stoneBrick', 'blackstone']);
	cuboid(cells, 'ae2Controller', [-1, -1, -2], [1, 1, -2]);
	for (let x = -6; x <= -3; x++) {
		put(cells, 'ae2Drive', x, -1, -1);
		put(cells, 'ae2Drive', x, 0, -1);
	}
	for (let x = 3; x <= 6; x++) {
		put(cells, 'ae2Assembler', x, -1, -1);
		put(cells, 'ae2Assembler', x, 0, -1);
	}
	for (let x = -2; x <= 2; x++) {
		put(cells, 'ae2Controller', x, -2, 0);
		put(cells, 'ae2Controller', x, -2, 1);
	}
	for (const x of [-6, -4, -2, 0, 2, 4, 6]) put(cells, 'glowstone', x, 2, -1);
};

const moltenBasin = (cells: BlockCell[]) => {
	floor(cells, ['blackstone', 'stoneBrick']);
	cuboid(cells, 'copper', [-4, -2, -2], [4, -2, 2]);
	cuboid(cells, 'stoneBrick', [-5, -1, -3], [-5, 0, 3]);
	cuboid(cells, 'stoneBrick', [5, -1, -3], [5, 0, 3]);
	cuboid(cells, 'stoneBrick', [-4, -1, -3], [4, 0, -3]);
	cuboid(cells, 'stoneBrick', [-4, -1, 3], [4, 0, 3]);
	for (let x = -3; x <= 3; x++) {
		for (let z = -1; z <= 1; z++) put(cells, 'dwCrystallizedSteel', x, -1, z);
	}
	for (const x of [-4, 4]) {
		put(cells, 'createGearbox', x, 1, 0);
		put(cells, 'createPress', x, 2, 0);
	}
};

const cavePlant = (cells: BlockCell[]) => {
	floor(cells, ['stone', 'cobble']);
	for (let x = -8; x <= 8; x++) {
		const ceiling = 2 + ((x + 8) % 3);
		for (let z = -4; z <= -2; z++) {
			put(cells, 'stone', x, ceiling, z);
			if (x % 3 === 0 && z === -2) put(cells, 'amethyst', x, ceiling - 1, z);
		}
	}
	cuboid(cells, 'stone', [-8, -2, -4], [-8, 2, 1]);
	cuboid(cells, 'stone', [8, -2, -4], [8, 2, 1]);
	machineBase(cells, -3, 0, 'mekCrusher');
	machineBase(cells, 0, 0, 'mekEnrichment');
	machineBase(cells, 3, 0, 'ae2Assembler');
	for (const x of [-5, 5]) put(cells, 'dwCrystallizedSteel', x, -1, 1);
};

const dimensionPorts = (cells: BlockCell[]) => {
	const islands: {
		readonly center: number;
		readonly ground: BlockType;
		readonly building: BlockType;
	}[] = [
		{center: -5, ground: 'grass', building: 'stoneBrick'},
		{center: 0, ground: 'blackstone', building: 'netherBrick'},
		{center: 5, ground: 'endStone', building: 'purpur'},
	];
	for (const island of islands) {
		cuboid(cells, island.ground, [island.center - 2, -3, -2], [island.center + 2, -3, 2]);
		cuboid(cells, island.ground, [island.center - 1, -2, -1], [island.center + 1, -2, 1]);
		put(cells, island.building, island.center - 1, -1, -1);
		put(cells, island.building, island.center, -1, -1);
		put(cells, island.building, island.center + 1, -1, -1);
		put(cells, 'glowstone', island.center, 0, -1);
		machineBase(cells, island.center, 0, 'mekEnrichment');
	}
	for (let x = -4; x <= 4; x++) put(cells, 'ae2Controller', x, -1, 2);
};

const dispatchStation = (cells: BlockCell[]) => {
	floor(cells, ['stoneBrick', 'cobble']);
	for (let x = -7; x <= 7; x++) {
		put(cells, 'createCasing', x, -2, 1);
		put(cells, 'createBelt', x, -1, 1);
	}
	cuboid(cells, 'dwTerminal', [-6, 0, -1], [-5, 1, -1]);
	for (let x = 3; x <= 5; x++) {
		put(cells, 'obsidian', x, -1, -2);
		put(cells, 'obsidian', x, 2, -2);
	}
	for (const y of [0, 1]) {
		put(cells, 'obsidian', 2, y, -2);
		put(cells, 'obsidian', 6, y, -2);
	}
};

const heartWorks = (cells: BlockCell[]) => {
	floor(cells, ['stoneBrick', 'blackstone']);
	cuboid(cells, 'createCasing', [-4, -1, -2], [4, 1, -2]);
	for (const [x, type] of [
		[-5, 'dwMemory1'],
		[-3, 'dwMemory1'],
		[-1, 'dwMemory3'],
		[1, 'dwMemory3'],
		[3, 'dwMemory5'],
		[5, 'dwMemory5'],
	] as const) {
		machineBase(cells, x, 0, type);
	}
	cuboid(cells, 'ae2Controller', [-1, -1, 1], [1, 1, 1]);
	for (let x = -6; x <= 6; x += 2) put(cells, 'lampOn', x, 3, -1);
};

const finaleFactory = (cells: BlockCell[]) => {
	floor(cells, ['grass', 'stoneBrick']);
	for (let x = -7; x <= 7; x++) {
		put(cells, 'createCasing', x, -2, -1);
		put(cells, 'createBelt', x, -1, -1);
	}
	for (const x of [-6, -3, 0, 3, 6]) {
		machineBase(cells, x, -2, x % 2 === 0 ? 'mekFactory' : 'mekEnrichment');
		put(cells, 'glowstone', x, 1, -2);
	}
	cuboid(cells, 'ae2Controller', [-1, -1, 2], [1, 1, 2]);
	for (const x of [-8, 8]) {
		put(cells, 'obsidian', x, -1, 2);
		put(cells, 'obsidian', x, 0, 2);
		put(cells, 'obsidian', x, 1, 2);
	}
};

const buildStructure = (chapterId: ChapterId): BlockCell[] => {
	const cells: BlockCell[] = [];
	switch (chapterId) {
		case 'world':
			for (let x = -8; x <= 8; x++) {
				for (let z = -4; z <= 3; z++) put(cells, 'grass', x, -3, z);
			}
			addPortalFrame(cells, 0, -2, -3);
			for (let z = -3; z <= 2; z++) {
				put(cells, 'stoneBrick', -1, -2, z);
				put(cells, 'stoneBrick', 0, -2, z);
				put(cells, 'stoneBrick', 1, -2, z);
			}
			tree(cells, -7, -1);
			tree(cells, 7, -2);
			machineBase(cells, 5, 0, 'mekCrusher');
			machineBase(cells, 6, 0, 'mekEnrichment');
			put(cells, 'createGearbox', 5, 1, -1);
			put(cells, 'createBelt', 6, -1, 1);
			break;
		case 'resources':
			resourceField(cells);
			break;
		case 'create':
			createWorkshop(cells);
			break;
		case 'factory':
			factoryLine(cells);
			break;
		case 'rpm':
			floor(cells, ['stoneBrick', 'blackstone']);
			for (let x = -6; x <= 6; x += 2) {
				put(cells, 'createGearbox', x, -1, -1);
				put(cells, 'createCasing', x, 0, -1);
				put(cells, 'lampOn', x, 2, -1);
			}
			put(cells, 'createCog', -4, 1, -1);
			put(cells, 'createCog', 0, 1, -1);
			put(cells, 'createCog', 4, 1, -1);
			put(cells, 'dwMemory1', -6, -1, 2);
			put(cells, 'dwMemory3', 0, -1, 2);
			put(cells, 'dwMemory5', 6, -1, 2);
			break;
		case 'network':
			networkRoom(cells);
			break;
		case 'molten':
			moltenBasin(cells);
			break;
		case 'caves':
			cavePlant(cells);
			break;
		case 'dimensions':
			dimensionPorts(cells);
			break;
		case 'dispatch':
			dispatchStation(cells);
			break;
		case 'heart':
			heartWorks(cells);
			break;
		case 'finale':
			finaleFactory(cells);
			break;
	}
	return cells;
};

const CameraTrack: React.FC<{frame: number; chapterId: ChapterId}> = ({frame, chapterId}) => {
	const camera = useThree((state) => state.camera);
	useLayoutEffect(() => {
		const activeCamera = camera as PerspectiveCameraType;
		const closeUp = chapterId === 'molten' || chapterId === 'heart';
		const angle = (frame / 900) * Math.PI * 2;
		activeCamera.position.set(
			Math.sin(angle) * (closeUp ? 0.42 : 0.72),
			4.7 + Math.sin(angle) * 0.18,
			closeUp ? 17.2 : 18.5,
		);
		activeCamera.lookAt(0, -0.95, 0);
		activeCamera.updateProjectionMatrix();
		activeCamera.updateMatrixWorld();
	}, [camera, chapterId, frame]);
	return null;
};

const BlockBatch: React.FC<{type: BlockType; cells: readonly BlockCell[]}> = ({type, cells}) => {
	const ref = useRef<import('three').InstancedMesh>(null);
	const geometry = useMemo(() => new BoxGeometry(1, 1, 1), []);
	const object = useMemo(() => new Object3D(), []);
	const facePaths = textures[type];
	const uniquePaths = useMemo(() => Array.from(new Set(facePaths)), [facePaths]);
	const loadedTextures = useLoader(
		TextureLoader,
		uniquePaths.map((path) => staticFile(path)),
	);
	const materials = useMemo(() => {
		const byPath = new Map<string, MeshStandardMaterial>();
		uniquePaths.forEach((path, index) => {
			const texture = loadedTextures[index];
			texture.colorSpace = SRGBColorSpace;
			texture.magFilter = NearestFilter;
			texture.minFilter = NearestFilter;
			texture.generateMipmaps = false;
			byPath.set(
				path,
				new MeshStandardMaterial({map: texture, roughness: 1, metalness: 0}),
			);
		});
		return facePaths.map((path) => byPath.get(path)!);
	}, [facePaths, loadedTextures, uniquePaths]);

	useLayoutEffect(() => {
		if (!ref.current) return;
		cells.forEach((cell, index) => {
			object.position.set(...cell.position);
			object.rotation.set(0, cell.rotationY ?? 0, 0);
			object.updateMatrix();
			ref.current?.setMatrixAt(index, object.matrix);
		});
		ref.current.instanceMatrix.needsUpdate = true;
	}, [cells, object]);

	return <instancedMesh ref={ref} args={[geometry, materials, cells.length]} />;
};

const BlockField: React.FC<{cells: readonly BlockCell[]}> = ({cells}) => {
	const groups = useMemo(() => {
		const grouped = new Map<BlockType, BlockCell[]>();
		for (const cell of cells) {
			const current = grouped.get(cell.type) ?? [];
			current.push(cell);
			grouped.set(cell.type, current);
		}
		return Array.from(grouped.entries());
	}, [cells]);
	return (
		<>
			{groups.map(([type, blocks]) => (
				<BlockBatch key={type} type={type} cells={blocks} />
			))}
		</>
	);
};

const CropRows: React.FC<{chapterId: ChapterId}> = ({chapterId}) => {
	const texture = useLoader(
		TextureLoader,
		staticFile('assets/block-atlas/minecraft/textures/block/wheat_stage7.png'),
	);
	const material = useMemo(() => {
		texture.colorSpace = SRGBColorSpace;
		texture.magFilter = NearestFilter;
		texture.minFilter = NearestFilter;
		return new MeshBasicMaterial({map: texture, transparent: true, alphaTest: 0.12, side: DoubleSide});
	}, [texture]);
	if (chapterId !== 'resources') return null;
	return (
		<>
			{Array.from({length: 20}, (_, index) => {
				const x = 3.5 + (index % 5);
				const z = -1.5 + Math.floor(index / 5);
				return (
					<group key={index} position={[x, -1.15, z]}>
						<mesh>
							<planeGeometry args={[0.78, 1.1]} />
							<primitive object={material} attach="material" />
						</mesh>
						<mesh rotation={[0, Math.PI / 2, 0]}>
							<planeGeometry args={[0.78, 1.1]} />
							<primitive object={material} attach="material" />
						</mesh>
					</group>
				);
			})}
		</>
	);
};

const MovingPackage: React.FC<{chapterId: ChapterId; frame: number}> = ({chapterId, frame}) => {
	const texture = useLoader(
		TextureLoader,
		staticFile('assets/block-atlas/minecraft/textures/block/oak_planks.png'),
	);
	const material = useMemo(() => {
		texture.colorSpace = SRGBColorSpace;
		texture.magFilter = NearestFilter;
		texture.minFilter = NearestFilter;
		return new MeshStandardMaterial({map: texture, roughness: 1});
	}, [texture]);
	if (!['create', 'factory', 'dispatch'].includes(chapterId)) return null;
	const progress = (frame % 180) / 180;
	const x = -6.2 + progress * 12.4;
	const y = chapterId === 'create' ? -0.35 : -0.2;
	const z = chapterId === 'create' ? 1 : 1.6;
	return (
		<group position={[x, y, z]} rotation={[0.08, frame * 0.018, 0]}>
			<mesh material={material}>
				<boxGeometry args={[0.62, 0.62, 0.62]} />
			</mesh>
			<mesh position={[0, 0, 0.316]}>
				<boxGeometry args={[0.44, 0.09, 0.03]} />
				<meshStandardMaterial color="#f2d28f" />
			</mesh>
		</group>
	);
};

const MoltenCrystals: React.FC<{frame: number}> = ({frame}) => {
	const texture = useLoader(
		TextureLoader,
		staticFile(
			'assets/block-atlas/dimensionworks_cave_factory/textures/block/crystallized_molten_steel_flow.png',
		),
	);
	const material = useMemo(() => {
		texture.colorSpace = SRGBColorSpace;
		texture.magFilter = NearestFilter;
		texture.minFilter = NearestFilter;
		return new MeshStandardMaterial({map: texture, roughness: 0.35, metalness: 0.25});
	}, [texture]);
	const progress = Math.min(1, frame / 899);
	return (
		<>
			{[-3, -1, 1, 3].map((x, index) => {
				const height = 0.38 + progress * (0.5 + (index % 2) * 0.48);
				return (
					<mesh
						key={x}
						position={[x, -0.45 + height / 2, index % 2 === 0 ? 0 : 1]}
						material={material}
					>
						<boxGeometry args={[0.72, height, 0.72]} />
					</mesh>
				);
			})}
		</>
	);
};

const PortalGlow: React.FC<{chapterId: ChapterId}> = ({chapterId}) => {
	const texture = useLoader(
		TextureLoader,
		staticFile('assets/block-atlas/minecraft/textures/block/nether_portal.png'),
	);
	const material = useMemo(() => {
		texture.colorSpace = SRGBColorSpace;
		texture.magFilter = NearestFilter;
		texture.minFilter = NearestFilter;
		return new MeshBasicMaterial({map: texture, color: '#b879ff', transparent: true, opacity: 0.72});
	}, [texture]);
	if (chapterId !== 'world') return null;
	return (
		<mesh position={[0, 0.5, -2.94]} material={material}>
			<planeGeometry args={[2.8, 3.7]} />
		</mesh>
	);
};

export const MinecraftChapterWorld: React.FC<{chapterId: ChapterId}> = ({chapterId}) => {
	const frame = useCurrentFrame();
	const {width, height} = useVideoConfig();
	const cells = useMemo(() => buildStructure(chapterId), [chapterId]);

	return (
		<div
			style={{
				position: 'absolute',
				inset: 0,
				background: 'linear-gradient(180deg, #0a1521 0%, #162431 52%, #080b12 100%)',
			}}
		>
			<ThreeCanvas
				width={width}
				height={height}
				camera={{position: [0, 0.35, 17.4], fov: 36}}
				style={{position: 'absolute', inset: 0}}
			>
				<color attach="background" args={['#101925']} />
				<ambientLight intensity={1.55} color="#d7e4ee" />
				<directionalLight position={[5, 9, 8]} intensity={2.2} color="#fff1d9" />
				<pointLight position={[-7, 3, 5]} intensity={18} color="#7fd8ff" distance={34} />
				<pointLight position={[7, 2, -4]} intensity={11} color="#ffc47c" distance={28} />
				<mesh position={[0, -3.65, -4]}>
					<planeGeometry args={[44, 28]} />
					<meshStandardMaterial color="#172028" roughness={1} />
				</mesh>
				<CameraTrack frame={frame} chapterId={chapterId} />
				<BlockField cells={cells} />
				<CropRows chapterId={chapterId} />
				<MovingPackage chapterId={chapterId} frame={frame} />
				<MoltenCrystals frame={frame} />
				<PortalGlow chapterId={chapterId} />
			</ThreeCanvas>
			<div
				style={{
					position: 'absolute',
					inset: 0,
					pointerEvents: 'none',
					background:
						'linear-gradient(90deg, rgba(2,5,12,0.32) 0%, rgba(2,5,12,0.02) 52%, rgba(2,5,12,0.08) 100%), linear-gradient(0deg, rgba(2,5,12,0.28) 0%, transparent 34%, rgba(2,5,12,0.16) 100%)',
				}}
			/>
		</div>
	);
};
