package plotter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

final class Ghosts {
    static void render(RenderLevelStageEvent event, Plans plans, BlockPos target,
                       Selection stamp, int color, boolean erase) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var game = Minecraft.getInstance();
        var camera = event.getCamera().getPosition();
        var buffers = game.renderBuffers().bufferSource();
        var type = RenderType.debugFilledBox();
        var position = new BlockPos.MutableBlockPos();
        var stack = event.getPoseStack();
        boolean drawn = false;
        for (var layer : plans.layers) {
            double y = layer.height - camera.y;
            if (!layer.visible || !layer.project || Math.abs(y) > 96) continue;
            for (var entry : layer.cells.entrySet()) {
                var point = entry.getKey();
                double x = point.x() - camera.x, z = point.z() - camera.z;
                if (x * x + z * z + y * y > 96 * 96) continue;
                position.set(point.x(), layer.height, point.z());
                if (!game.level.hasChunkAt(position) || !game.level.getBlockState(position).canBeReplaced()) continue;
                int rgb = entry.getValue().color();
                LevelRenderer.addChainedFilledBoxVertices(stack, buffers.getBuffer(type),
                    x + .025, y + .025, z + .025, x + .975, y + .975, z + .975,
                    ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f,
                    layer.opacity / 220f);
                drawn = true;
            }
        }
        if (target != null) {
            var points = stamp == null || erase ? java.util.Set.of(new Geometry.Point(0, 0)) : stamp.pattern.keySet();
            for (var offset : points) {
                if (offset.x() > 96 || offset.z() > 96) continue;
                double x = target.getX() + offset.x() - camera.x;
                double y = target.getY() - camera.y;
                double z = target.getZ() + offset.z() - camera.z;
                int rgb = erase ? 0xff3344 : stamp == null ? color : stamp.pattern.get(offset).color();
                LevelRenderer.addChainedFilledBoxVertices(stack, buffers.getBuffer(type),
                    x, y, z, x + 1, y + 1, z + 1, ((rgb >> 16) & 255) / 255f,
                    ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, .55f);
                drawn = true;
            }
        }
        if (drawn) buffers.endBatch(type);
    }
}
