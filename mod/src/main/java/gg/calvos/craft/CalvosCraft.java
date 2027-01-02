package gg.calvos.craft;

import gg.calvos.craft.ciudad.Altavoz;
import gg.calvos.craft.ciudad.EnCubos;
import gg.calvos.craft.ciudad.Esqueleto;
import gg.calvos.craft.ciudad.Estatua;
import gg.calvos.craft.ciudad.Mandamas;
import gg.calvos.craft.ciudad.MapaBedrock;
import gg.calvos.craft.ciudad.Muebles;
import gg.calvos.craft.ciudad.MusicaFiesta;
import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.ciudad.Obras;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Senales;
import gg.calvos.craft.ciudad.Tumbas;
import gg.calvos.craft.ciudad.Vida;
import gg.calvos.craft.juego.Ambientes;
import gg.calvos.craft.juego.Anuncios;
import gg.calvos.craft.juego.Armas;
import gg.calvos.craft.juego.Auras;
import gg.calvos.craft.juego.Acceso;
import gg.calvos.craft.juego.AccesoLauncher;
import gg.calvos.craft.juego.Administradores;
import gg.calvos.craft.juego.Amigos;
import gg.calvos.craft.juego.Bases;
import gg.calvos.craft.juego.Espalda;
import gg.calvos.craft.juego.Mochila;
import gg.calvos.craft.juego.Baul;
import gg.calvos.craft.juego.BaulMorado;
import gg.calvos.craft.juego.Bienvenida;
import gg.calvos.craft.juego.Buscador;
import gg.calvos.craft.juego.Cabecillas;
import gg.calvos.craft.juego.Cabezas;
import gg.calvos.craft.juego.Calvomatica;
import gg.calvos.craft.juego.Camino;
import gg.calvos.craft.juego.Carga;
import gg.calvos.craft.juego.Citas;
import gg.calvos.craft.juego.Consejos;
import gg.calvos.craft.juego.Comandos;
import gg.calvos.craft.juego.Combate;
import gg.calvos.craft.juego.Caza;
import gg.calvos.craft.juego.Concurso;
import gg.calvos.craft.juego.Construir;
import gg.calvos.craft.juego.Contrarreloj;
import gg.calvos.craft.juego.Cuentas;
import gg.calvos.craft.juego.Central;
import gg.calvos.craft.juego.Deshacer;
import gg.calvos.craft.juego.Discord;
import gg.calvos.craft.juego.Gestos;
import gg.calvos.craft.juego.Recorrido;
import gg.calvos.craft.juego.Vinculos;
import gg.calvos.craft.juego.Economia;
import gg.calvos.craft.juego.Encargos;
import gg.calvos.craft.juego.Entradas;
import gg.calvos.craft.juego.Existencias;
import gg.calvos.craft.juego.Explora;
import gg.calvos.craft.juego.Ganadores;
import gg.calvos.craft.juego.Feria;
import gg.calvos.craft.juego.Fiesta;
import gg.calvos.craft.juego.Fiestas;
import gg.calvos.craft.juego.Mareo;
import gg.calvos.craft.juego.Formularios;
import gg.calvos.craft.juego.Inmobiliaria;
import gg.calvos.craft.juego.Invitados;
import gg.calvos.craft.juego.IvyChat;
import gg.calvos.craft.juego.Juegos;
import gg.calvos.craft.juego.Lista;
import gg.calvos.craft.juego.Localizador;
import gg.calvos.craft.juego.Lugares;
import gg.calvos.craft.juego.Luz;
import gg.calvos.craft.juego.MenuMusica;
import gg.calvos.craft.juego.Mercado;
import gg.calvos.craft.juego.MenuRestaurar;
import gg.calvos.craft.juego.MenuTaller;
import gg.calvos.craft.juego.Mostrador;
import gg.calvos.craft.juego.Jornal;
import gg.calvos.craft.juego.Expositor;
import gg.calvos.craft.juego.Miniaturas;
import gg.calvos.craft.juego.Indicacion;
import gg.calvos.craft.juego.Misiones;
import gg.calvos.craft.juego.Monumento;
import gg.calvos.craft.juego.Necesita;
import gg.calvos.craft.juego.Muestrario;
import gg.calvos.craft.juego.Musica;
import gg.calvos.craft.juego.Nombres;
import gg.calvos.craft.juego.Novedades;
import gg.calvos.craft.juego.ObjetoBase;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Paqueteria;
import gg.calvos.craft.juego.Parcelas;
import gg.calvos.craft.juego.Paseo;
import gg.calvos.craft.juego.PiezaBase;
import gg.calvos.craft.juego.Portales;
import gg.calvos.craft.juego.Perfil;
import gg.calvos.craft.juego.Personales;
import gg.calvos.craft.juego.Peticiones;
import gg.calvos.craft.juego.Proteccion;
import gg.calvos.craft.juego.Propio;
import gg.calvos.craft.juego.Prueba;
import gg.calvos.craft.juego.Rango;
import gg.calvos.craft.juego.Recompensas;
import gg.calvos.craft.juego.Recuento;
import gg.calvos.craft.juego.Rehechos;
import gg.calvos.craft.juego.Reinicio;
import gg.calvos.craft.juego.Ropa;
import gg.calvos.craft.juego.Rotulos;
import gg.calvos.craft.juego.Salvaje;
import gg.calvos.craft.juego.SeBusca;
import gg.calvos.craft.juego.SeCompra;
import gg.calvos.craft.juego.Taller;
import gg.calvos.craft.juego.Servicios;
import gg.calvos.craft.juego.Suelto;
import gg.calvos.craft.juego.Suerte;
import gg.calvos.craft.juego.Tesoros;
import gg.calvos.craft.juego.JefeMazmorra;
import gg.calvos.craft.juego.PielesBedrock;
import gg.calvos.craft.juego.PlanoMazmorras;
import gg.calvos.craft.juego.Rumores;
import gg.calvos.craft.juego.TituloVisible;
import gg.calvos.craft.juego.TumbasCerca;
import gg.calvos.craft.juego.Vaciado;
import gg.calvos.craft.juego.VentanaRuleta;
import gg.calvos.craft.juego.Vestidor;
import gg.calvos.craft.juego.Viajes;
import gg.calvos.craft.juego.Vistas;
import gg.calvos.craft.juego.Voz;
import gg.calvos.craft.juego.Zonas;
import gg.calvos.craft.red.AciertoPayload;
import gg.calvos.craft.red.AdemanPayload;
import gg.calvos.craft.red.CubosPayload;
import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.EspaldaPayload;
import gg.calvos.craft.red.EsqueletoPayload;
import gg.calvos.craft.red.CuentasFloodgate;
import gg.calvos.craft.red.GestoPuestoPayload;
import gg.calvos.craft.red.GestosPayload;
import gg.calvos.craft.red.LauncherAccion;
import gg.calvos.craft.red.LauncherAuthPayload;
import gg.calvos.craft.red.LauncherClaveIncorrecta;
import gg.calvos.craft.red.LauncherRechazo;
import gg.calvos.craft.red.ListaPayload;
import gg.calvos.craft.red.LugaresPayload;
import gg.calvos.craft.red.LuzPropia;
import gg.calvos.craft.red.MareoPayload;
import gg.calvos.craft.red.MuestrarioPayload;
import gg.calvos.craft.red.PielPayload;
import gg.calvos.craft.red.TecladoPayload;
import gg.calvos.craft.red.TumbasPayload;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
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
	/** De lado a lado: 16 000 bloques desde el centro. Se puede subir cuando haga falta; bajarlo dejaría bases fuera. */
	private static final double BORDE_MUNDO = 32000;
	public static final boolean MUSICA = FabricLoader.getInstance().isModLoaded("audioplayer");
	private static MinecraftServer servidor;
	private static boolean mundoNuevo;

	public static MinecraftServer servidor() {
		return servidor;
	}

	@Override
	public void onInitializeServer() {
		Registro.limpiar();
		Guardado.registrar();
		Autoguardado.registrar();
		Alivio.registrar();
		Memoria.registrar();
		Plantillas.registrar();
		PayloadTypeRegistry.serverboundPlay().register(LauncherAuthPayload.TYPE, LauncherAuthPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LauncherClaveIncorrecta.TYPE, LauncherClaveIncorrecta.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(LauncherAccion.TYPE, LauncherAccion.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LauncherRechazo.TYPE, LauncherRechazo.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ListaPayload.TYPE, ListaPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(TumbasPayload.TYPE, TumbasPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AmigosPayload.TYPE, AmigosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LugaresPayload.TYPE, LugaresPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(EspaldaPayload.TYPE, EspaldaPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PielPayload.TYPE, PielPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GestoPuestoPayload.TYPE, GestoPuestoPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LuzPropia.TYPE, LuzPropia.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(GestosPayload.TYPE, GestosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GestosPayload.TYPE, GestosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(TecladoPayload.TYPE, TecladoPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(EsqueletoPayload.TYPE, EsqueletoPayload.STREAM_CODEC);
		Esqueleto.adelantar();
		PayloadTypeRegistry.clientboundPlay().register(MareoPayload.TYPE, MareoPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AciertoPayload.TYPE, AciertoPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AdemanPayload.TYPE, AdemanPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MuestrarioPayload.TYPE, MuestrarioPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CubosPayload.TYPE, CubosPayload.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(LauncherAccion.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> Acceso.recibirAccion(ctx.player(), payload.accion()))
		);
		ServerPlayNetworking.registerGlobalReceiver(LauncherAuthPayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> Acceso.recibirLauncher(ctx.player(), payload))
		);
		ResourceLoader.registerBuiltinPack(
			Identifier.fromNamespaceAndPath(ID, "servidor"), FabricLoader.getInstance().getModContainer(ID).orElseThrow(), PackActivationType.ALWAYS_ENABLED
		);
		if (FabricLoader.getInstance().isModLoaded("polymer-resource-pack")) {
			PaqueteRecursos.registrar();
		}
		Muebles.registrar();
		BaulMorado.registrar();
		Entradas.registrar();
		Estatua.registrar();
		Miniaturas.registrar();
		Expositor.registrar();
		Muestrario.registrar();
		Bases.registrar();
		Mochila.registrar();
		Vestidor.registrar();
		VentanaRuleta.registrar();
		Espalda.registrar();
		Senales.registrar();
		Rehechos.registrar();
		Jornal.registrar();
		if (FabricLoader.getInstance().isModLoaded("placeholder-api")) {
			Rotulos.registrar();
		}
		if (MUSICA) {
			Musica.registrar();
		}
		Vida.registrar();
		MapaBedrock.registrar();
		Camino.registrar();
		Amigos.registrar();
		AccesoLauncher.registrar();
		Juegos.registrar(); // Antes que Proteccion: en su mundo mandan sus reglas.
		Contrarreloj.registrar();
		Carga.registrar();
		Cabecillas.registrar();
		Tesoros.registrar();
		JefeMazmorra.registrar();
		Mandamas.registrar();
		Rumores.registrar();
		Proteccion.registrar();
		Combate.registrar();
		Cabezas.registrar();
		Obra.registrar();
		Baul.registrar();
		Deshacer.registrar();
		Discord.registrar();
		Recuento.registrar();
		Copias.registrar();
		Reinicio.registrar();
		Anuncios.registrar();
		Peticiones.registrar();
		Indicacion.registrar();
		Buscador.registrar();
		IvyChat.registrar();
		CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> Comandos.registrar(d));
		Identifier alFinal = Identifier.fromNamespaceAndPath(ID, "nombres"); // Después de los comandos de todos los mods.
		CommandRegistrationCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, alFinal);
		CommandRegistrationCallback.EVENT.register(alFinal, (d, acceso, entorno) -> {
			Nombres.registrar(d);
			Administradores.reservar(d);
		});
		Calvomatica.registrar();
		Armas.registrar();
		Feria.registrar();
		Propio.registrar();
		Taller.registrar();
		Recorrido.registrar();
		Gestos.registrar();
		ServerLifecycleEvents.SERVER_STARTING.register(s -> {
			servidor = s;
			mundoNuevo = Parcelas.cargar(s);
			Cuentas.cargar();
			Amigos.cargar();
			Administradores.cargar(s);
			Existencias.cargar(s);
			Ganadores.cargar(s);
			Recuento.cargar(s);
			Bases.cargar(s);
			PlanoMazmorras.cargar(s);
			Paqueteria.cargar(s);
			Novedades.cargar(s);
			Central.cargar(s);
			AccesoLauncher.cargar(s);
			Obras.abrir(s, mundoNuevo);
		});
		ServerLifecycleEvents.SERVER_STARTED.register(CalvosCraft::preparar);
		ServerLifecycleEvents.SERVER_STARTED.register(Carga::cargar);
		if (FabricLoader.getInstance().isModLoaded("floodgate")) {
			ServerLifecycleEvents.SERVER_STARTED.register(s -> CuentasFloodgate.preparar());
		}
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
			Prueba.terminarTodas(s);
			Reinicio.recoger();
			Noria.desmontarTodos(s.overworld());
			Suelto.terminarTodos();
			Calvomatica.cerrar(null);
			Suerte.cerrar(null);
			Fiesta.cerrar();
			Cabecillas.retirar();
			Mandamas.retirar();
			Tesoros.retirar(s);
			Bases.guardar();
			Vaciado.terminar(s.overworld());
			Discord.ivy("🔧 El servidor se apaga");
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
			IvyChat.cerrar();
			Central.cerrar();
			Discord.cerrar();
		});
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			Vaciado.tick(s.overworld());
			Obras.tick(s.overworld());
			Viajes.tick(s);
			EnCubos.tick(s.getTickCount());
			Salvaje.tick(s);
			Encargos.tick(s);
			SeBusca.tick(s);
			Economia.tick(s);
			Recuento.tick(s);
			Misiones.tick(s);
			Fiestas.tick(s);
			Zonas.tick(s);
			Prueba.tick(s); // Antes de los que guardan el inventario.
			Obra.tick(s);
			Juegos.tick(s);
			Contrarreloj.tick();
			Carga.tick(s);
			Concurso.tick(s);
			Citas.tick(s);
			Consejos.tick(s);
			Paseo.tick(s);
			Caza.tick(s);
			Explora.tick(s);
			Cabecillas.tick(s);
			Tesoros.tick(s);
			JefeMazmorra.tick(s);
			Mandamas.tick();
			Rumores.tick(s);
			Miniaturas.tick(s);
			Expositor.tick(s);
			Muestrario.tick(s);
			Bases.tick(s);
			Mochila.tick(s);
			Vestidor.tick(s);
			Espalda.tick(s);
			Vinculos.tick(s);
			Monumento.tick(s);
			TumbasCerca.tick(s);
			Recompensas.tick(s);
			Invitados.tick(s);
			Rango.tick(s);
			Portales.tick(s);
			Acceso.tick(s);
			AccesoLauncher.tick(s);
			Voz.tick(s);
			Bienvenida.tick(s);
			Vistas.tick(s);
			Lista.tick(s);
			Amigos.tick(s);
			Localizador.tick(s);
			Lugares.tick(s);
			TituloVisible.tick(s);
			if (MUSICA) {
				Musica.tick(s);
			}
			Tumbas.tick(s);
			Vida.tick(s.overworld());
			Noria.tick(s.overworld());
			Calvomatica.tick(s);
			Armas.tick(s);
			Personales.tick(s);
			Feria.tick(s);
			SeCompra.tick(s);
			Ambientes.tick(s);
			Suerte.tick(s);
			Fiesta.tick(s);
			Mareo.tick(s);
			MusicaFiesta.tick(s);
			Servicios.tick(s);
			Altavoz.tickTodos(); // Después de los que ponen música.
			Baul.tick(s); // Después de los que dan premios.
			Luz.tick(s);
			PielesBedrock.tick(s);
		});
		ServerPlayerEvents.JOIN.register(Bienvenida::reanimar); // Lo primero: solo a los vivos se les devuelve lo guardado.
		ServerPlayerEvents.JOIN.register(Prueba::limpiar);
		ServerPlayerEvents.JOIN.register(Juegos::recuperar);
		ServerPlayerEvents.JOIN.register(Obra::deshacer);
		ServerPlayerEvents.JOIN.register(Administradores::entrar);
		ServerPlayerEvents.JOIN.register(Bases::visto);
		ServerPlayerEvents.JOIN.register(TituloVisible::entrar);
		ServerPlayerEvents.JOIN.register(PielesBedrock::entrar);
		ServerPlayerEvents.JOIN.register(Ropa::preparar);
		ServerPlayerEvents.AFTER_RESPAWN.register((antes, ahora, vivo) -> Obra.reaparecer(ahora));
		ServerPlayerEvents.AFTER_RESPAWN.register((antes, ahora, vivo) -> ObjetoBase.renacer(ahora));
		// No vale ServerPlayConnectionEvents.DISCONNECT: llega por el hilo de red, y aquí se tocan el mundo y el inventario.
		ServerPlayerEvents.LEAVE.register(j -> {
			Prueba.limpiar(j);
			Paqueteria.salir(j);
			Juegos.desconectar(j);
			Obra.deshacer(j);
			Mercado.salir(j.getUUID());
			Armas.salir(j.getUUID());
			Personales.soltar(j);
			Feria.salir(j);
			Recorrido.salir(j.getUUID());
			Ambientes.salir(j.getUUID());
			Luz.salir(j.getUUID());
			Espalda.salir(j.getUUID());
			PielesBedrock.salir(j.getUUID());
			Mochila.salir(j.getUUID());
			Vestidor.salir(j.getUUID());
			Auras.olvidar(j.getUUID());
			Formularios.salir(j.getUUID());
			Miniaturas.salir(j.getUUID());
			Expositor.salir(j.getUUID());
			Muestrario.salir(j.getUUID());
			PiezaBase.salir(j.getUUID());
			Bases.visto(j);
			MenuRestaurar.salir(j.getUUID());
			Mostrador.salir(j.getUUID());
			MenuTaller.salir(j.getUUID());
			Recompensas.retratar(j);
			Combate.desconectar(j);
			Viajes.olvidar(j, "se ha desconectado");
			Perfil.olvidar(j.getUUID());
			Zonas.olvidar(j.getUUID());
			Construir.apagar(j);
			Proteccion.olvidar(j.getUUID());
			Noria.salir(j);
			Misiones.salir(j);
			Bienvenida.salir(j);
			Calvomatica.cerrar(j.getUUID());
			Suerte.cerrar(j.getUUID());
			Fiesta.salir(j);
			Acceso.olvidar(j.getUUID());
			AccesoLauncher.olvidar(j.getUUID());
			Lista.olvidar(j.getUUID());
			Amigos.salir(j);
			Necesita.olvidar(j.getUUID());
			Lugares.olvidar(j.getUUID());
			TituloVisible.salir(j);
			if (MUSICA) {
				MenuMusica.salir(j.getUUID());
			}
			Voz.olvidar(j.getUUID());
			Portales.olvidar(j.getUUID());
			Paseo.salir(j.getUUID());
			Parcelas.guardar();
		});
	}

	private static void preparar(MinecraftServer s) {
		s.setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, Plano.SPAWN, 180, 0));
		double borde = s.overworld().getWorldBorder().getSize();
		// Mayor que 1.0E7 es el de un mundo nuevo, sin límite. Uno más ancho que el nuestro, puesto a mano, se respeta.
		if (borde < BORDE_MUNDO || borde > 1.0E7) {
			s.overworld().getWorldBorder().setCenter(0, 0);
			s.overworld().getWorldBorder().setSize(BORDE_MUNDO);
		}
		Bienvenida.crearLimbo(s);
		Obras.preparar(s.overworld(), mundoNuevo);
		Vida.preparar(s.overworld());
		Misiones.comprobar();
		Inmobiliaria.reanudar();
		for (String regla : new String[] {"respawn_radius 0", "show_advancement_messages false", "players_sleeping_percentage 50", "locator_bar false"}) {
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "gamerule minecraft:" + regla);
		}
		Discord.ivy("✅ CalvosCraft está en marcha: `minecraft.calvos.gg`");
		LOG.info("CalvosCraft listo: {} parcelas", Plano.PARCELAS.stream().filter(Plano::existe).count());
	}
}
