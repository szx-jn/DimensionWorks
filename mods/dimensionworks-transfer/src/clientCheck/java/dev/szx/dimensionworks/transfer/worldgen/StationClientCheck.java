package dev.szx.dimensionworks.transfer.worldgen;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import com.simibubi.create.content.decoration.palettes.AllPaletteBlocks;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity;
import com.kreidev.cmpackagecouriers.CourierTarget;
import com.kreidev.cmpackagecouriers.plane.CardboardPlaneManager;
import com.kreidev.cmpackagecouriers.plane.CardboardPlaneItem;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.client.StationOpening;
import dev.szx.dimensionworks.transfer.client.StormSky;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.CameraType;
import com.simibubi.create.content.logistics.box.PackageEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class StationClientCheck {
    private static final boolean ENABLED = Boolean.getBoolean("dimensionworks.stationClientCheck");
    private static int age, sample;
    private static volatile int flashes;
    private static long lastFrame = -1;
    private static long began, end;
    private static volatile boolean finished, fixed;
    private static volatile float lookYaw, lookPitch;
    private static volatile String shot;
    private static volatile boolean done;

    @SubscribeEvent
    public static void lightning(EntityJoinLevelEvent event) {
        if (ENABLED && event.getLevel().isClientSide() && event.getEntity() instanceof LightningBolt) flashes++;
    }

    @SubscribeEvent
    public static void server(ServerTickEvent.Post event) {
        if (!ENABLED || done) return;
        var level = event.getServer().overworld();
        if (level.players().isEmpty()) return;
        var player = level.players().getFirst();
        var data = RelayWorldData.get(level);
        require(data != null && data.entry() != null, "没有生成中继站");
        var entry = data.entry();
        age++;
        if (age == 30) {
            require(entry.equals(player.blockPosition()) && entry.equals(level.getSharedSpawnPos()), "未在室内出生：" + player.position());
            require(level.getBlockState(entry.offset(0, 0, 8)).is(AllBlocks.BELT.get())
                && level.getBlockState(entry.offset(2, 1, 22)).is(AllBlocks.PACKAGE_FROGPORT.get()),
                "断桥 Create 物流线不正确：belt=" + level.getBlockState(entry.offset(0, 0, 8))
                    + " frogport=" + level.getBlockState(entry.offset(2, 1, 22)));
            var sourcePort = (FrogportBlockEntity) level.getBlockEntity(entry.offset(-2, 1, 12));
            var receivingPort = (FrogportBlockEntity) level.getBlockEntity(entry.offset(2, 1, 22));
            var firstChainPos = entry.offset(-4, 3, 12);
            var secondChainPos = entry.offset(-4, 3, 22);
            var firstChain = (ChainConveyorBlockEntity) level.getBlockEntity(firstChainPos);
            var secondChain = (ChainConveyorBlockEntity) level.getBlockEntity(secondChainPos);
            require(sourcePort != null && receivingPort != null
                    && "发件台".equals(sourcePort.addressFilter)
                    && "前哨".equals(receivingPort.addressFilter)
                    && sourcePort.target != null && receivingPort.target != null,
                "蛙港地址或链式目标未配置");
            require(firstChain != null && secondChain != null
                    && firstChain.connections.contains(secondChainPos.subtract(firstChainPos))
                    && secondChain.connections.contains(firstChainPos.subtract(secondChainPos)),
                "蛙港链式传送带未互连");
            var routeProbe = PackageItem.containing(java.util.List.of(new ItemStack(Items.IRON_INGOT)));
            PackageItem.addAddress(routeProbe, "前哨");
            require(firstChain.routingTable.getExitFor(routeProbe).equals(secondChainPos.subtract(firstChainPos)),
                "蛙港链式传送带没有把“前哨”路由到收件端");
            var bridgeShaft = (KineticBlockEntity) level.getBlockEntity(entry.offset(-5, 2, 17));
            var bridgeGearbox = (KineticBlockEntity) level.getBlockEntity(entry.offset(-5, 2, 12));
            var waterwheel = (KineticBlockEntity) level.getBlockEntity(entry.offset(-6, 2, 12));
            WDTransfer.LOGGER.info("蛙港动力：首端={} 末端={} 桥轴={} 桥齿轮箱={} 水轮={}",
                firstChain.getSpeed(), secondChain.getSpeed(), bridgeShaft.getSpeed(),
                bridgeGearbox.getSpeed(), waterwheel.getSpeed());
            require(firstChain.getSpeed() != 0 && secondChain.getSpeed() != 0,
                "蛙港链式传送带未接入水轮动力：首端=" + firstChain.getSpeed()
                    + "，末端=" + secondChain.getSpeed());
            require(level.getFluidState(entry.offset(-6, 0, 5)).isEmpty()
                    && level.getFluidState(entry.offset(-6, 0, 13)).isEmpty(),
                "水轮导水槽向桥下漏水");
            var paperKit = (Container) level.getBlockEntity(entry.offset(18, 0, 0));
            var plane = paperKit.getItem(0);
            var planePackage = CardboardPlaneItem.getPackage(plane);
            var paperTarget = CourierTarget.getActiveTarget("前哨");
            var paperSign = level.getBlockState(entry.offset(4, 0, 22));
            require(plane.getItem() instanceof CardboardPlaneItem
                    && PackageItem.isPackage(planePackage)
                    && "前哨".equals(PackageItem.getAddress(planePackage))
                    && paperKit.getItem(1).getCount() == 8
                    && paperKit.getItem(2).getCount() == 1
                    && paperKit.getItem(3).getCount() == 1
                    && paperTarget != null,
                "纸飞机目标无效：plane=" + plane.getItem()
                    + " package=" + planePackage.getItem()
                    + " address=" + PackageItem.getAddress(planePackage)
                    + " parts=" + paperKit.getItem(1).getCount()
                    + " locators=" + paperKit.getItem(2).getCount()
                    + "+" + paperKit.getItem(3).getCount()
                    + " target=" + CourierTarget.activeTargets.keySet()
                    + " sign=" + paperSign);
            require(((CardboardPlaneItem) plane.getItem()).fire(plane, level,
                    new Vec3(entry.getX() + .5, entry.getY() + 1, entry.getZ() + .5),
                    player.getYRot(), player.getXRot()),
                "纸飞机没有接受有效收件置物台并起飞");
            require(level.getEntitiesOfClass(PackageEntity.class, new net.minecraft.world.phys.AABB(entry).inflate(9)).size() == 2,
                "两件开工货物没有落在站内");
            require(!level.getBlockState(entry.offset(0, 14, 0)).isAir()
                && level.getBlockState(entry.below()).is(Blocks.SPRUCE_PLANKS), "值班室没有屋顶或地板");
            require(level.getBlockState(entry.offset(1, 14, 0)).is(AllPaletteBlocks.FRAMED_GLASS.get())
                && level.getBlockState(entry.offset(17, 5, 2)).is(Blocks.DEEPSLATE_BRICKS),
                "仓库采光屋脊或服务翼未生成");
            var firstStair = level.getBlockState(entry.offset(21, -1, 2));
            require(level.getBlockState(entry.offset(0, 8, 11)).isAir(), "装卸场视点没有留空");
            require(level.getBlockState(entry.offset(0, 8, 12)).is(AllPaletteBlocks.FRAMED_GLASS.get()),
                "装卸雨棚没有采光玻璃");
            require(level.getBlockState(entry.offset(20, 1, 2)).isAir(), "服务翼东侧门被堵");
            require(firstStair.is(Blocks.POLISHED_ANDESITE_STAIRS)
                && firstStair.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.WEST,
                "地面入口第一格阶梯错误，入口=" + entry + "，目标=" + firstStair
                    + "，上层=" + level.getBlockState(entry.offset(21, 0, 2))
                    + "，下层=" + level.getBlockState(entry.offset(21, -2, 2))
                    + "，后一格=" + level.getBlockState(entry.offset(22, -2, 2)));
            require(level.getBlockState(entry.offset(-18, 1, 0)).is(Blocks.CYAN_TERRACOTTA)
                && level.getBlockState(entry.offset(-18, 2, 0)).is(Blocks.LANTERN)
                && level.getBlockState(entry.offset(18, 1, 3)).is(Blocks.CYAN_TERRACOTTA),
                "服务翼资源桶的青色标记或吊灯没有生成");
            var survival = (Container) level.getBlockEntity(entry.offset(-18, 0, -3));
            require(survival.countItem(Items.WATER_BUCKET) == 1
                && survival.countItem(Items.BREAD) == 24
                && survival.countItem(Items.STONE_PICKAXE) == 1
                && survival.countItem(Items.TORCH) == 32,
                "西侧开工补给桶物资不全");
            var food = (Container) level.getBlockEntity(entry.offset(-18, 0, 0));
            require(food.countItem(Items.COOKED_BEEF) == 16 && food.countItem(Items.COOKED_COD) == 16,
                "西侧食物补给桶物资不全");
            require(level.getBlockState(entry.offset(-2, 2, 6)).is(AllBlocks.ENCASED_FAN.get())
                && level.getBlockState(entry.offset(-1, -1, 7)).is(Blocks.POLISHED_BLACKSTONE)
                && level.getBlockState(entry.offset(-1, 0, 7)).is(Blocks.OBSIDIAN),
                "废土工坊的鼓风机与黑曜石熔渣没有生成");
            require(level.getBlockState(entry.offset(-11, 0, -5)).is(AllBlocks.INDUSTRIAL_IRON_BLOCK.get())
                && level.getBlockState(entry.offset(10, 0, 8)).is(Blocks.COAL_BLOCK)
                && level.getBlockState(entry.offset(-7, 4, 5)).is(Blocks.COBWEB),
                "废土风的蛛网或角落堆料没有生成");
            var oreChest = (Container) level.getBlockEntity(entry.offset(8, 0, -5));
            require(oreChest.countItem(Items.IRON_INGOT) == 2
                && oreChest.countItem(Items.COPPER_INGOT) == 2
                && oreChest.countItem(Items.GOLD_INGOT) == 1,
                "遗留熟矿箱内容不正确");
            var rack = (Container) level.getBlockEntity(entry.offset(4, 1, 0));
            require(rack.countItem(AllBlocks.SHAFT.asItem()) == 4
                && rack.countItem(AllItems.BELT_CONNECTOR.get()) == 1
                && rack.countItem(AllItems.ANDESITE_ALLOY.get()) == 4,
                "备料架工坊件不全");
            rack.removeItem(1, 1);
            StationEvents.arrive(new PlayerEvent.PlayerLoggedInEvent(player));
            require(rack.countItem(AllBlocks.SHAFT.asItem()) == 3 && player.getInventory().countItem(AllBlocks.SHAFT.asItem()) == 0,
                "重登重复补货或往玩家背包直接发货");
            ((Container) level.getBlockEntity(entry.offset(-3, 2, 4))).setItem(0, new ItemStack(Items.WHEAT));
            move(player, entry.offset(-12, 12, 39), -160, 11);
            WDTransfer.LOGGER.info("站内出生和开工物资检查通过：{}", entry);
        }
        if (age == 110) shot = "station-inside";
        if (age == 140) {
            for (var offset : new BlockPos[]{entry.offset(-6, 2, 4), entry.offset(-3, 2, 2), entry.offset(-3, 1, 4)}) {
                var machine = (KineticBlockEntity) level.getBlockEntity(offset);
                WDTransfer.LOGGER.info("站内机器：{} 转速 {}", machine.getBlockState(), machine.getSpeed());
                require(machine.getSpeed() != 0, "传动中断：" + machine.getBlockState());
            }
            for (int i = 0; i < 4; i++) {
                var pos = data.belt().south(i);
                var belt = (BeltBlockEntity) level.getBlockEntity(pos);
                WDTransfer.LOGGER.info("传送带分段：{} 状态 {} 转速 {} 控制段 {} 控制转速 {}",
                    pos, level.getBlockState(pos), belt == null ? "无方块实体" : belt.getSpeed(),
                    belt == null ? "无" : belt.getController(), belt == null || belt.getControllerBE() == null
                        ? "无" : belt.getControllerBE().getSpeed());
            }
            var belt = (BeltBlockEntity) level.getBlockEntity(data.belt());
            require(belt != null && belt.getControllerBE() != null && Math.abs(belt.getControllerBE().getSpeed()) > 0,
                "传送带没有接入水车动力");
            move(player, entry.offset(0, 0, 2), 72, 4);
        }
        if (age == 90) {
            var delivered = ((DepotBlockEntity) level.getBlockEntity(entry.offset(3, 0, 22))).getHeldItem();
            require(PackageItem.isPackage(delivered)
                    && "前哨".equals(PackageItem.getAddress(delivered)),
                "纸飞机未把包裹送到带地址牌的收件置物台");
        }
        if (age == 188) shot = "station-workshop";
        if (age == 215) move(player, entry.offset(-12, 12, 39), -160, 11);
        if (age == 260) {
            var output = (Container) level.getBlockEntity(entry.offset(-2, 0, 4));
            require(output.countItem(AllItems.WHEAT_FLOUR.get()) >= 1, "站内磨石没有产出面粉");
        }
        if (age == 350) shot = "station-day";
        if (age == 380) move(player, entry, 0, 3);
        if (age == 420) {
            if (began == 0) {
                require(data.stormEnd() == 0, "尚未触碰就出现风暴");
                var record = player.server.getAdvancements().get(net.minecraft.resources.ResourceLocation.parse("dimensionworks_rpm_limit:gear_heart_equipped"));
                require(!player.getAdvancements().getOrStartProgress(record).isDone(), "到达传送带前提前融合");
            }
        }
        if (age == 470) {
            fixed = false;
            require(began != 0, "自动入站没有开始开场");
            var record = player.server.getAdvancements().get(net.minecraft.resources.ResourceLocation.parse("dimensionworks_rpm_limit:gear_heart_equipped"));
            require(player.getAdvancements().getOrStartProgress(record).isDone(), "自动撞击没有融合齿轮之心");
            require(data.opening() && data.stormEnd() - data.stormStart() == 80_000, "开场风暴时长错误或未融合");
            end = data.stormEnd();
        }
        if (age == 730) {
            require(finished && sample == 13, "双光、落雷或镜头归位演出未完成");
            StationEvents.runaway(player);
            require(end == data.stormEnd(), "重复触碰延长风暴");
        }
        if (age == 760) move(player, entry.offset(-12, 12, 39), -160, -3);
        if (age == 750) {
            require(data.active(System.currentTimeMillis()) && !level.getLevelData().isRaining(), "风暴未局部生效");
            require(StormEvents.rainingAt(level, entry) && !StormEvents.rainingAt(level, entry.offset(161, 0, 4)), "降雨超出范围");
            var copy = RelayWorldData.load(data.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()));
            require(copy.entry().equals(entry) && copy.stormEnd() == data.stormEnd() && !copy.firstFusion(entry, end), "站点或天气保存异常");
            require(copy.opening() && copy.active(end - 1) && !copy.active(end), "开场风暴没有准时结束");
            long hour = copy.stormStart() + 3_600_000;
            require(!copy.due(hour - 1) && copy.due(hour), "后续风暴没有按现实小时调度");
            copy.advance(hour + 123);
            require(!copy.due(hour + 124) && copy.due(hour + 3_600_000), "后续风暴重复触发或漂移");
            shot = "station-storm";
        }
        if (age == 780) move(player, entry.offset(-12, 12, 39), -70, -3);
        if (age == 810) shot = "station-east";
        if (age == 840) move(player, entry.offset(0, 8, 11), 0, 54);
        if (age == 905) shot = "station-break";
        if (age == 940) {
            require(flashes >= 40, "开场雷电数量未达到 50 倍目标：" + flashes);
            level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(), "dw storm stop");
            require(data.stormEnd() == 0 && !data.firstFusion(entry, end), "停止风暴或一次性标记异常");
        }
        if (age == 990) {
            require(!level.isRaining(), "天气没有恢复");
            inspectRift(level, player);
        }
        if (age == 1330) shot = "station-rift";
        if (age == 1360) {
            WDTransfer.LOGGER.info("零号中继站检查通过：入站、物资、风暴、落雷、退场、自然裂谷");
            done = true;
        }
    }

    private static void inspectRift(ServerLevel level, ServerPlayer player) {
        var source = level.getChunkSource();
        var shape = RiftShape.at(level.getSeed(), player.getBlockX(), player.getBlockZ());
        record Candidate(int x, int z, int surface) {}
        var candidates = new java.util.ArrayList<Candidate>();
        var visited = new java.util.HashSet<Long>();
        for (int u = -shape.halfLength() + 64; u <= shape.halfLength() - 64; u += 16) {
            int axis = (int) Math.round(shape.axisOffset(u));
            int x = shape.alongX() ? shape.x() + u : shape.x() + axis;
            int z = shape.alongX() ? shape.z() + axis : shape.z() + u;
            if (shape.depth(x, z) < 80) continue;
            long chunk = net.minecraft.world.level.ChunkPos.asLong(x >> 4, z >> 4);
            if (!visited.add(chunk)) continue;
            int surface = source.getGenerator().getBaseHeight(
                x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState());
            if (surface >= 66) candidates.add(new Candidate(x, z, surface));
        }
        candidates.sort(java.util.Comparator.comparingInt(Candidate::surface).reversed());
        int bestDepth = Integer.MIN_VALUE;
        BlockPos bestPos = BlockPos.ZERO;
        int bestSurface = 0, bestBottom = 0;
        int attempts = 0;
        for (var candidate : candidates) {
            if (attempts++ == 24) break;
            int a = candidate.x(), b = candidate.z(), surface = candidate.surface();
            level.getChunk(a >> 4, b >> 4);
            int bottom = level.getHeight(Heightmap.Types.WORLD_SURFACE, a, b);
            int depth = surface - bottom;
            if (depth > bestDepth) {
                bestDepth = depth;
                bestPos = new BlockPos(a, bottom, b);
                bestSurface = surface;
                bestBottom = bottom;
            }
            if (depth < 80 || bottom <= level.getMinBuildHeight()) continue;
            if (!level.getBlockState(new BlockPos(a, bottom - 1, b)).is(Blocks.BEDROCK)) continue;
            WDTransfer.LOGGER.info("裂谷位置：{}，原始地表 {}，底部 {}，实际深度 {}，基岩贯通=true",
                shape, surface, bottom, depth);
            move(player, new BlockPos(a + (shape.alongX() ? -10 : 0), surface + 15, b + (shape.alongX() ? 0 : -10)),
                shape.alongX() ? -90 : 0, 61);
            return;
        }
        throw new AssertionError("探测范围内没有实际深度至少 80 格的裂谷核心：shape=" + shape
            + "，候选区块=" + candidates.size() + "，best=" + bestPos + "，实际深度=" + bestDepth
            + "，原始地表=" + bestSurface + "，裂谷底=" + bestBottom);
    }

    private static void move(ServerPlayer player, BlockPos pos, float yaw, float pitch) {
        lookYaw = yaw;
        lookPitch = pitch;
        fixed = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(player.serverLevel(), pos.getX() + .5, pos.getY(), pos.getZ() + .5, yaw, pitch);
    }

    @SubscribeEvent
    public static void capture(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
        if (!ENABLED || !Boolean.getBoolean("dimensionworks.transferDemoCapture") || began == 0) return;
        long frame = (net.minecraft.Util.getMillis() - began) / 50;
        if (frame > 310 || frame == lastFrame) return;
        lastFrame = frame;
        var mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, "runaway-%03d.png".formatted(frame), mc.getMainRenderTarget(), message -> {});
    }

    @SubscribeEvent
    public static void client(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        var mc = Minecraft.getInstance();
        if (done) { mc.stop(); return; }
        if (mc.player == null) return;
        if (mc.screen instanceof StationOpening) {
            require(!finished, "本机已播放的开场再次触发");
            if (began == 0) began = net.minecraft.Util.getMillis();
            var elapsed = net.minecraft.Util.getMillis() - began;
            int[] frames = {820, 1780, 2750, 3900, 5250, 6300, 6950, 7750, 8700, 9600, 10100, 11100, 12000};
            if (sample < frames.length && elapsed >= frames[sample]) {
                shot = "fusion-" + sample++;
                WDTransfer.LOGGER.info("开场帧 {}：{}", sample, mc.gameRenderer.getMainCamera().getPosition());
                if (sample == 6) require(mc.gameRenderer.getMainCamera().getPosition().y > mc.player.getY() + 35, "镜头未追上光球");
                if (sample == 7) require(StormSky.strength(mc.level, 0) > .95 && mc.level.isRaining(),
                    "双光尚未抵达云层，天气就绪过晚");
            }
        } else if (mc.screen != null) return;
        else if (began != 0 && !finished) {
            require(sample == 13 && mc.options.getCameraType() == CameraType.FIRST_PERSON, "没有恢复第一人称");
            finished = true;
        }
        mc.options.hideGui = true;
        if (fixed) {
            mc.player.getAbilities().flying = true;
            mc.player.setDeltaMovement(Vec3.ZERO);
            mc.player.setYRot(lookYaw);
            mc.player.setXRot(lookPitch);
        }
        if (shot != null) {
            if (shot.equals("station-storm")) require(StormSky.strength(mc.level, 0) > .95 && mc.level.isRaining(), "局部降雨未同步");
            Screenshot.grab(mc.gameDirectory, shot + ".png", mc.getMainRenderTarget(), message -> WDTransfer.LOGGER.info("{}", message.getString()));
            shot = null;
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
