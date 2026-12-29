package gg.calvos.craft;

import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Vida;
import gg.calvos.craft.juego.Acceso;
import gg.calvos.craft.juego.Bienvenida;
import gg.calvos.craft.juego.Calvomatica;
import gg.calvos.craft.juego.Combate;
import gg.calvos.craft.juego.Comandos;
import gg.calvos.craft.juego.Discord;
import gg.calvos.craft.juego.IvyChat;
import gg.calvos.craft.juego.Parcelas;
import gg.calvos.craft.juego.Portales;
import gg.calvos.craft.juego.Proteccion;
import gg.calvos.craft.juego.Vaciado;
import gg.calvos.craft.red.LauncherAuthPayload;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Parte de servidor. No se carga en los clientes: en un mundo de un jugador el mod no cambia nada. */
public final class CalvosCraft implements DedicatedServerModInitializer {
	public static final String ID = "calvoscraft";
	public static final Logger LOG = LoggerFactory.getLogger("CalvosCraft");
	public static final ResourceKey<Level> LIMBO = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(ID, "limbo"));
	private static final double BORDE_MUNDO = 12000;
	private static MinecraftServer servidor;

	public static MinecraftServer servidor() {
		return servidor;
	}

	@Override
	public void onInitializeServer() {
		PayloadTypeRegistry.playC2S().register(LauncherAuthPayload.TYPE, LauncherAuthPayload.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(LauncherAuthPayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> Acceso.recibirLauncher(ctx.player(), payload))
		);
		ResourceLoader.registerBuiltinPack(
			Identifier.fromNamespaceAndPath(ID, "servidor"), FabricLoader.getInstance().getModContainer(ID).orElseThrow(), PackActivationType.ALWAYS_ENABLED
		);
		if (FabricLoader.getInstance().isModLoaded("polymer-resource-pack")) {
			PaqueteRecursos.registrar();
		}
		Vida.registrar();
		Proteccion.registrar();
		Combate.registrar();
		Discord.registrar();
		IvyChat.registrar();
		CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> Comandos.registrar(d));
		ServerLifecycleEvents.SERVER_STARTING.register(s -> {
			servidor = s;
			Parcelas.cargar(s);
		});
		ServerLifecycleEvents.SERVER_STARTED.register(CalvosCraft::preparar);
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
			Noria.desmontarTodos(s.overworld());
			Calvomatica.cerrar(null);
			Vaciado.terminar(s.overworld());
			Discord.ivy("🔧 El servidor se apaga");
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
			IvyChat.cerrar();
			Discord.cerrar();
		});
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			Vaciado.tick(s.overworld());
			Portales.tick(s);
			Acceso.tick(s);
			Bienvenida.tick(s);
			Vida.tick(s.overworld());
			Noria.tick(s.overworld());
			Calvomatica.tick(s);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((red, s) -> {
			Noria.salir(red.player);
			Bienvenida.salir(red.player);
			Calvomatica.cerrar(red.player.getUUID());
			Acceso.olvidar(red.player.getUUID());
			Portales.olvidar(red.player.getUUID());
		});
	}

	private static void preparar(MinecraftServer s) {
		s.setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, Plano.SPAWN, 180, 0));
		if (s.overworld().getWorldBorder().getSize() > 1.0E7) {
			s.overworld().getWorldBorder().setCenter(0, 0);
			s.overworld().getWorldBorder().setSize(BORDE_MUNDO);
		}
		Bienvenida.crearLimbo(s);
		Vida.preparar(s.overworld());
		for (String regla : new String[] {"respawn_radius 0", "show_advancement_messages false"}) {
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "gamerule minecraft:" + regla);
		}
		Discord.ivy("✅ CalvosCraft está en marcha: `calvos.gg`");
		LOG.info("CalvosCraft listo: {} parcelas", Plano.PARCELAS.size());
	}
}
