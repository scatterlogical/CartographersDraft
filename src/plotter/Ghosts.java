package plotter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

final class Ghosts {
    static void render(RenderLevelStageEvent event, Plans plans, BlockPos target,
                       Selection stamp, Preferences prefs, boolean erase, boolean hidden) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var game = Minecraft.getInstance();
        var camera = event.getCamera().getPosition();
        var buffers = game.renderBuffers().bufferSource();
        var type = RenderType.debugFilledBox();
        var position = new BlockPos.MutableBlockPos();
        var stack = event.getPoseStack();
        boolean drawn = false;
        for (var layer : plans.layers) {
            if (hidden || !layer.visible || !layer.project || (prefs.solo && layer != plans.current())) continue;
            for (var entry : layer.cells.entrySet()) {
                var point = entry.getKey();
                double x = point.x() - camera.x, z = point.z() - camera.z;
                double radius = prefs.range * prefs.range;
                if (x * x + z * z > radius) continue;
                position.set(point.x(), layer.height, point.z());
                if (!game.level.hasChunkAt(position)) continue;
                int height = layer.height;
                if (layer.terrain) {
                    Integer sample = layer.elevations.get(point);
                    if (sample == null) {
                        sample = surface(point.x(), point.z());
                        if (sample <= game.level.getMinBuildHeight()) continue;
                        layer.elevations.put(point, sample);
                        plans.sampled = true;
                    }
                    height = sample;
                    position.setY(height);
                }
                double y = height - camera.y;
                if (x * x + z * z + y * y > radius) continue;
                boolean done = !game.level.getBlockState(position).canBeReplaced();
                if (done && !prefs.complete) continue;
                int rgb = done ? 0x64ff78 : entry.getValue().color();
                double bottom = done ? 1.005 : .025;
                double top = done ? 1.035 : .975;
                LevelRenderer.addChainedFilledBoxVertices(stack, buffers.getBuffer(type),
                    x + .025, y + bottom, z + .025, x + .975, y + top, z + .975,
                    ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f,
                    prefs.alpha / 100f);
                drawn = true;
            }
        }
        if (target != null) {
            var points = stamp == null || erase ? java.util.Set.of(new Geometry.Point(0, 0)) : stamp.pattern.keySet();
            for (var offset : points) {
                if (offset.x() > prefs.range || offset.z() > prefs.range) continue;
                double x = target.getX() + offset.x() - camera.x;
                double y = target.getY() - camera.y;
                double z = target.getZ() + offset.z() - camera.z;
                if (plans.current().terrain) {
                    int wx = target.getX() + offset.x(), wz = target.getZ() + offset.z();
                    if (!game.level.hasChunkAt(position.set(wx, target.getY(), wz))) continue;
                    y = surface(wx, wz) - camera.y;
                }
                int rgb = erase ? 0xff3344 : stamp == null ? prefs.color : stamp.pattern.get(offset).color();
                LevelRenderer.addChainedFilledBoxVertices(stack, buffers.getBuffer(type),
                    x, y, z, x + 1, y + 1, z + 1, ((rgb >> 16) & 255) / 255f,
                    ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, .55f);
                drawn = true;
            }
        }
        if (drawn) buffers.endBatch(type);
    }

    private static int surface(int x, int z) {
        return Minecraft.getInstance().level.getHeight(
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }
}
