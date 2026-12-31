package prueba;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.multiplayer.*;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.*;
public class Prueba implements ClientModInitializer {
  Path in = Path.of("ordenes.txt"), out = Path.of("salida.txt");
  Deque<String> cola = new ArrayDeque<>(); int espera = 0; String serie; int sigue = 0; String donde; int van = 0, son = 0, cada = 1, cuenta = 0;
  void log(String s){ try { Files.writeString(out, s+"\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);} catch(Exception e){} }
  public void onInitializeClient(){
    ClientReceiveMessageEvents.GAME.register((m,o)->log((o?"[barra] ":"[chat] ")+m.getString()));
    ClientTickEvents.END_CLIENT_TICK.register(mc->{
      if (mc.gui.overlay()==null && Files.exists(in)) try { cola.addAll(Files.readAllLines(in)); Files.delete(in);} catch(Exception e){}
      if (van<son && cuenta++%cada==0) { String f=String.format("%s_%03d.png",serie,van++); Screenshot.grab(mc.gameDirectory,f,mc.gameRenderer.mainRenderTarget(),1,c->{}); }
      if (sigue-->0 && mc.level!=null) { var sb=new StringBuilder("sigue"); String[] q=donde.split(","); for (var e: mc.level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,new AABB(Double.parseDouble(q[0])-20,Double.parseDouble(q[1])-20,Double.parseDouble(q[2])-20,Double.parseDouble(q[0])+20,Double.parseDouble(q[1])+20,Double.parseDouble(q[2])+20))) sb.append(String.format(Locale.ROOT," %d:%.4f:%.4f:%.3f",e.getId(),e.getX(),e.getY(),e.getXRot())); log(sb.toString()); }
      if (espera>0){espera--;return;}
      String l=cola.poll(); if(l==null||l.isBlank())return;
      try { hacer(mc,l);} catch(Throwable e){ log("ERROR "+l+" "+e);} });
  }
  void hacer(Minecraft mc,String l) throws Exception {
    String[] p=l.split(" ",2); String a=p.length>1?p[1]:"";
    switch(p[0]){
      case "conecta", "conectasin" -> { ServerData d=new ServerData("x",a,ServerData.Type.OTHER); d.setResourcePackStatus(l.startsWith("conectasin")?ServerData.ServerPackStatus.DISABLED:ServerData.ServerPackStatus.ENABLED); ConnectScreen.startConnecting(new TitleScreen(),mc,ServerAddress.parseString(a),d,false,null);}
      case "cmd" -> mc.player.connection.sendCommand(a);
      case "chat" -> mc.player.connection.sendChat(a);
      case "espera" -> espera=Integer.parseInt(a);
      case "foto" -> Screenshot.grab(mc.gameDirectory,a+".png",mc.gameRenderer.mainRenderTarget(),1,c->log("foto "+a));
      case "serie" -> { String[] q=a.split(" "); serie=q[0]; son=Integer.parseInt(q[1]); cada=Integer.parseInt(q[2]); van=0; cuenta=0; }
      case "sigue" -> { String[] q=a.split(" "); donde=q[1]; sigue=Integer.parseInt(q[0]); }
      case "talla" -> { String[] q=a.split(" "); mc.getWindow().setWindowed(Integer.parseInt(q[0]),Integer.parseInt(q[1])); }
      case "escala" -> { mc.options.guiScale().set(Integer.parseInt(a)); }
      case "agacha" -> mc.options.keyShift.setDown(a.equals("si"));
      case "mira" -> { String[] q=a.split(" "); mc.player.setYRot(Float.parseFloat(q[0])); mc.player.setXRot(Float.parseFloat(q[1])); }
      case "hud" -> { if (mc.gui.hud.isHidden()!=a.equals("no")) mc.gui.hud.toggle(); }
      case "cierra" -> { if (mc.player != null && mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer(); else mc.gui.setScreen(null); }
      case "anda" -> { mc.options.keyUp.setDown(true); }
      case "salta" -> { mc.options.keyJump.setDown(true); }
      case "tecla" -> net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(a)); // Por su nombre: key.keyboard.f6
      case "para" -> { mc.options.keyUp.setDown(false); mc.options.keyJump.setDown(false); }
      case "donde" -> log("pos "+mc.player.position()+" "+mc.level.dimension().identifier()+" vida "+mc.player.getHealth()+" pantalla "+mc.gui.screen());
      case "bloque" -> { var q=a.split(" "); log("bloque "+a+" "+mc.level.getBlockState(new net.minecraft.core.BlockPos(Integer.parseInt(q[0]),Integer.parseInt(q[1]),Integer.parseInt(q[2]))));}
      case "rompe" -> { if(mc.hitResult instanceof BlockHitResult b && b.getType()!=HitResult.Type.MISS){ log("rompe "+b.getBlockPos()+" "+mc.gameMode.startDestroyBlock(b.getBlockPos(),b.getDirection())); } else log("rompe nada "+mc.hitResult);}
      case "usa" -> { if(mc.hitResult instanceof EntityHitResult e){ log("usa ent "+e.getEntity()+" "+mc.gameMode.interact(mc.player,e.getEntity(),e,InteractionHand.MAIN_HAND)); } else if(mc.hitResult instanceof BlockHitResult b && b.getType()!=HitResult.Type.MISS) log("usa "+b.getBlockPos()+" "+mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,b)); else log("usa item "+mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND)); }
      case "manten" -> mc.options.keyUse.setDown(a.equals("si"));
      case "pega" -> { if(mc.hitResult instanceof EntityHitResult e){ mc.gameMode.attack(mc.player,e.getEntity()); log("pega "+e.getEntity()); } else log("pega nada"); }
      case "hueco" -> mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId,Integer.parseInt(a),0,net.minecraft.world.inventory.ContainerInput.PICKUP,mc.player);
      case "mano" -> mc.player.getInventory().setSelectedSlot(Integer.parseInt(a));
      case "inv" -> { var sb=new StringBuilder("inv "); for(int i=0;i<36;i++){var s=mc.player.getInventory().getItem(i); if(!s.isEmpty())sb.append(i+":"+s+" ");} log(sb.toString()); }
      case "ventana" -> { var sb=new StringBuilder("ventana "+mc.gui.screen()+": "); recorre(mc.gui.screen(), w->{ if(w instanceof net.minecraft.client.gui.components.AbstractWidget q) sb.append("[").append(q.getClass().getSimpleName()).append(" ").append(q.getMessage().getString()).append("] "); }); log(sb.toString()); }
      case "boton" -> { boolean[] ya={false}; recorre(mc.gui.screen(), w->{ if(!ya[0] && w instanceof net.minecraft.client.gui.components.AbstractButton q && q.getMessage().getString().contains(a)){ ya[0]=true; q.onPress(new net.minecraft.client.input.KeyEvent(257,0,0)); } }); log("boton "+a+" "+ya[0]); }
      case "escribe" -> { int[] n={Integer.parseInt(a.split(" ",2)[0])}; String t=a.split(" ",2)[1]; recorre(mc.gui.screen(), w->{ if(w instanceof net.minecraft.client.gui.components.EditBox q && n[0]--==0) q.setValue(t); }); }
      case "avisos" -> { // Como una cuenta con todos los avisos de Realms pendientes.
        var f=com.mojang.realmsclient.RealmsAvailability.class.getDeclaredField("future"); f.setAccessible(true); f.set(null,java.util.concurrent.CompletableFuture.completedFuture(new com.mojang.realmsclient.RealmsAvailability.Result(com.mojang.realmsclient.RealmsAvailability.Type.SUCCESS)));
        for (String n: List.of("trialAvailable","hasUnreadNews","hasUnseenNotifications")) { var c=com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen.class.getDeclaredField(n); c.setAccessible(true); c.setBoolean(null,true); }
        net.minecraft.SharedConstants.IS_RUNNING_IN_IDE=false; // Sin el botón «TW», que solo sale al desarrollar.
        mc.gui.setScreen(new TitleScreen()); }
      case "medidas" -> { var sb=new StringBuilder("medidas "+mc.getWindow().getGuiScaledWidth()+"x"+mc.getWindow().getGuiScaledHeight()+": "); recorre(mc.gui.screen(), w->{ if(w instanceof net.minecraft.client.gui.components.AbstractWidget q) sb.append("[").append(q.getMessage().getString()).append(" ").append(q.getX()).append(",").append(q.getY()).append(" ").append(q.getWidth()).append("x").append(q.getHeight()).append("] "); }); log(sb.toString()); }
      case "arbol" -> { var d=mc.player.connection.getCommands(); var sb=new StringBuilder(); ramas(d.getRoot(),"/",sb,0); Files.writeString(Path.of(a+".txt"),sb.toString()); log("arbol "+d.getRoot().getChildren().size()); }
      case "sugiere" -> { mc.player.connection.getSuggestionsProvider(); var d=mc.player.connection.getCommands(); var r=d.parse(a,mc.player.connection.getSuggestionsProvider()); d.getCompletionSuggestions(r).thenAccept(x->log("sugiere "+a+" -> "+x.getList().stream().map(y->y.getText()).toList())); }
      case "fps" -> log("fps "+mc.getFps());
      case "fin" -> mc.stop();
      default -> log("?? "+l);
    }
    log("> "+l);
  }
  static void recorre(Object o, java.util.function.Consumer<Object> f){ if(o==null) return; f.accept(o); if(o instanceof net.minecraft.client.gui.components.events.ContainerEventHandler c) for(var h: java.util.List.copyOf(c.children())) recorre(h,f); }
  /** Una línea por cada forma de escribir un comando; * si se puede enviar así. */
  static void ramas(com.mojang.brigadier.tree.CommandNode<?> n, String antes, StringBuilder sb, int hondo) {
    var de = n.getRedirect()!=null ? n.getRedirect() : n;
    for (var h : de.getChildren().stream().sorted(Comparator.comparing(x->x.getName())).toList()) {
      String linea=antes+h.getUsageText();
      sb.append(linea).append(h.getCommand()!=null?" *":"").append("\n");
      if (hondo<6) ramas(h,linea+" ",sb,hondo+1);
    }
  }
}
