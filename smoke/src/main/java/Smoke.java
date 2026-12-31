package smoke;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.*;
import net.minecraft.client.Screenshot;
import java.io.File;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.*;
import net.minecraft.core.Direction;
import java.util.*;

@Mod("smoke")
public class Smoke {
    int state, frames;
    Minecraft mc;
    public Smoke(){ NeoForge.EVENT_BUS.addListener(this::tick); }
    void shot(String name) {
        Screenshot.grab(new File("."), name+".png", mc.getMainRenderTarget(), x -> {});
    }
    void tick(ClientTickEvent.Post ev) {
        mc = Minecraft.getInstance();
        if (mc.getOverlay()!=null) return;
        try {
            if(state==0 && mc.screen instanceof TitleScreen t) {
                state++;
                CreateWorldScreen.openFresh(mc,t);
            } else if(state==1 && mc.screen instanceof CreateWorldScreen c) {
                state++;
                c.getUiState().setGenerateStructures(false);
                c.getUiState().setName("DraftSmoke"+System.currentTimeMillis());
                c.getUiState().setWorldType(c.getUiState().getNormalPresetList().get(1));
                var method=c.getClass().getDeclaredMethod("onCreate");
                method.setAccessible(true);
                method.invoke(c);
            } else if(state>=2 && mc.player!=null && mc.level!=null) {
                frames++;
                if(frames==50) {
                    var input = CraftingInput.of(2,1,List.of(new ItemStack(Items.STICK),new ItemStack(Items.FEATHER)));
                    var recipe = mc.level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,mc.level)
                        .orElseThrow();
                    var quill = recipe.value().assemble(input,mc.level.registryAccess());
                    System.out.println("SMOKE crafted "+quill.getHoverName().getString()+" "+recipe.id());
                    mc.player.setItemInHand(InteractionHand.MAIN_HAND,quill);
                    mc.player.setXRot(30);
                    var target=mc.player.blockPosition().offset(0,-1,3);
                    mc.hitResult=new BlockHitResult(Vec3.atCenterOf(target),Direction.UP,target,false);
                    var use=new InputEvent.InteractionKeyMappingTriggered(1,mc.options.keyUse,
                        InteractionHand.MAIN_HAND);
                    NeoForge.EVENT_BUS.post(use);
                    System.out.println("SMOKE used "+use.isCanceled()+" at "+target.above());
                }
                if(frames==65) shot("tool");
                if(frames==80) {
                    System.out.println("SMOKE recipes "+mc.level.getRecipeManager().getRecipes().stream()
                        .filter(r->r.id().getNamespace().equals("cartographersdraft")).toList());
                    var ui=Class.forName("journeymap.client.ui.UIManager");
                    var map=ui.getMethod("getOrOpenFullscreenMap").invoke(ui.getField("INSTANCE").get(null));
                    for(int i=0;i<7;i++)map.getClass().getMethod("zoomIn").invoke(map);
                }
                if(frames==110) shot("verified");
                if(frames>110 && new File("go").delete()) {
                    var screen=mc.screen;
                    for(String line:java.nio.file.Files.readAllLines(java.nio.file.Path.of("actions"))) {
                        var a=line.split(" ");
                        if(a[0].equals("scale")){
                            mc.options.guiScale().set(Integer.parseInt(a[1]));
                            mc.resizeDisplay();
                            continue;
                        }
                        if(a[0].equals("pointer")){
                            org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),
                                Integer.parseInt(a[1]),Integer.parseInt(a[2]));
                            continue;
                        }
                        if(a[0].equals("key")){
                            NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Pre(screen,Integer.parseInt(a[1]),0,0));
                            continue;
                        }
                        if(a[0].equals("close")){mc.setScreen(null);continue;}
                        if(a[0].equals("quit")){mc.stop();continue;}
                        if(a[0].equals("shot")){shot(a[1]);continue;}
                        if(a[0].equals("map")){
                            var ui=Class.forName("journeymap.client.ui.UIManager");
                            ui.getMethod("getOrOpenFullscreenMap").invoke(ui.getField("INSTANCE").get(null));
                            continue;
                        }
                        int x=Integer.parseInt(a[1]),y=Integer.parseInt(a[2]);
                        NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Pre(screen,x,y,0));
                        if(a.length>3){
                            int endX=Integer.parseInt(a[3]),endY=Integer.parseInt(a[4]);
                            NeoForge.EVENT_BUS.post(new ScreenEvent.MouseDragged.Pre(screen,endX,endY,0,endX-x,endY-y));
                            x=endX;
                            y=endY;
                        }
                        NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Pre(screen,x,y,0));
                    }
                    System.out.println("SMOKE done "+mc.screen+" "+mc.player.position());
                }
            }
            if(mc.screen!=null&&mc.player==null&&mc.gui.getGuiTicks()%100==0)
                System.out.println("SMOKE screen "+mc.screen.getClass());
        }catch(Throwable e){e.printStackTrace();mc.stop();}
    }
}
