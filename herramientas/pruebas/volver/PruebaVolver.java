package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.GraveManager;
import eu.pb4.graves.grave.PositionedItemStack;
import eu.pb4.graves.other.VanillaInventoryMask;
import eu.pb4.polymer.common.impl.CommonConnectionExt;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.Obras;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Postes;
import gg.calvos.craft.red.DesdePayload;
import gg.calvos.craft.red.MisAmigosPayload;
import gg.calvos.craft.red.PantallaPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.fabricmc.fabric.api.networking.v1.context.PacketContextProvider;
import net.fabricmc.fabric.impl.networking.server.ServerNetworkingImpl;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * Recorre los menús como lo haría un jugador y comprueba que «Volver» regresa a la pantalla de la que se viene.
 * Un jugador fingido abre cada ventana, pulsa cada botón y, si se abre otra, pulsa «Volver»: tiene que acabar en la de antes, en la misma pestaña y en la misma página.
 * Lo hace tres veces: en Java sin nada, en Java con el modpack y en Bedrock. Con el modpack, además, desde las pantallas de su propio juego (el inventario, Escape, el mapa).
 * Se usa con volver.sh; el resultado queda en volver.tsv. En Bedrock guarda además en la carpeta «formularios» cada uno distinto que ve, con cómo se llega a él, para mirarlos todos con visor_bedrock.py.
 * Con «dibuja», en cambio, sigue un camino en Bedrock y guarda en formulario.json lo que se ve.
 */
public final class PruebaVolver implements ModInitializer {
	/** Hasta cuántas ventanas seguidas, y cuántas distintas de un mismo sitio (sus pestañas, sus páginas, sus fichas). */
	private static final int HONDO = 5, POR_SITIO = 14;
	/** De botones iguales (los de una lista), con probar los primeros basta. */
	private static final int IGUALES = 2;
	/** No abren nada que interese, o dejarían al jugador fuera de la prueba. */
	/** Cuántas ventanas de recetas se exploran en Bedrock. */
	private static final int RECETAS = 30;
	private static final Set<String> FUERA = Set.of("salir", "logout", "probarvolver");

	private enum Modo {
		SIN("Java sin el modpack"), CON("Java con el modpack"), TACTIL("Bedrock");

		final String nombre;

		Modo(String nombre) {
			this.nombre = nombre;
		}
	}

	private static volatile boolean trabajando;

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> d.register(
			Commands.literal("probarvolver").requires(Commands.hasPermission(Commands.LEVEL_OWNERS)).executes(c -> empezar(c.getSource(), ""))
				.then(Commands.argument("que", StringArgumentType.greedyString()).executes(c -> empezar(c.getSource(), StringArgumentType.getString(c, "que"))))
		));
	}

	/** @param que «sin», «con» o «tactil» para una sola forma de jugar, y detrás, si se quiere, cómo empieza la raíz o, para repartirlas entre varios servidores, qué parte: «2/3». «toca ivy@2» no pulsa más de dos botones seguidos */
	private static int empezar(CommandSourceStack fuente, String que) {
		if (trabajando) {
			return 0;
		}
		trabajando = true;
		Thread t = new Thread(() -> {
			try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(Path.of("volver.tsv"), StandardCharsets.UTF_8))) {
				String[] partes = que.split(" ", 2);
				if (partes[0].equals("dibuja")) {
					new PruebaVolver(Modo.TACTIL, "", w).dibujar(partes[1]);
					return;
				}
				for (Modo m : Modo.values()) {
					if (partes[0].isEmpty() || partes[0].equalsIgnoreCase(m.name()) || partes[0].equals("todo")) {
						new PruebaVolver(m, partes.length > 1 ? partes[1] : "", w).recorrer();
					}
				}
			} catch (Throwable e) {
				CalvosCraft.LOG.error("Prueba de «Volver»", e);
			} finally {
				trabajando = false;
				CalvosCraft.LOG.info("VOLVER: FIN");
			}
		}, "prueba-volver");
		t.setDaemon(true);
		t.start();
		return 1;
	}

	// ---- El jugador fingido ----

	private final MinecraftServer servidor = CalvosCraft.servidor();
	private final Modo modo;
	private final String solo;
	/** Cuántos botones seguidos se pulsan como mucho desde la entrada: «toca ivy@2». Sin ese dato, todos. */
	private final int hondo;
	private final PrintWriter salida;
	private ServerPlayer j;
	private EmbeddedChannel red;
	/** Lo que tiene delante, o null. */
	private Pantalla delante;
	/** El último formulario de Bedrock, tal como sale. */
	private Map<String, Object> formulario;
	/** Los que ya están en la carpeta. */
	private final Set<String> guardados = new HashSet<>();
	/** Lo último que le ha dicho el servidor en el chat. */
	private String dicho = "";
	private String cuenta, titulos;
	private final Map<String, Integer> resumen = new TreeMap<>();

	/** El que carga Fabric. */
	public PruebaVolver() {
		this(null, "", null);
	}

	private PruebaVolver(Modo modo, String solo, PrintWriter salida) {
		this.modo = modo;
		String[] partes = solo.split("@", 2);
		this.solo = partes[0];
		this.hondo = partes.length > 1 ? Integer.parseInt(partes[1]) : Integer.MAX_VALUE;
		this.salida = salida;
	}

	/** Un botón de lo que tiene delante. La clave junta los iguales de una lista. */
	private record Boton(String rotulo, String clave, Runnable pulsar) {
	}

	/** @param sitio qué ventana es, aunque cambie de pestaña o de página */
	private record Pantalla(String sitio, String titulo, List<Boton> botones, Object cual) {
		Set<String> rotulos() {
			return this.botones.stream().map(b -> igualar(b.rotulo)).collect(Collectors.toCollection(TreeSet::new));
		}

		String firma() {
			return this.sitio + this.rotulos();
		}

		/** Si solo pregunta algo antes de hacerlo: al salir de lo que venga después no se regresa a ella, sino a la ventana de antes. */
		boolean pregunta() {
			return this.cual.equals("casillas") || this.llamado("Cancelar", "Ahora no", "No, …", "Más tarde") != null;
		}

		/** Si es la misma pantalla, aunque haya cambiado una cifra o un botón. */
		boolean es(Pantalla otra) {
			if (otra == null || !mismo(this.sitio, otra.sitio)) {
				return false;
			}
			Set<String> a = this.rotulos(), b = otra.rotulos(), todos = new HashSet<>(a);
			todos.addAll(b);
			a.retainAll(b);
			return todos.isEmpty() || a.size() >= 0.6 * todos.size();
		}

		Boton llamado(String... nombres) {
			for (String n : nombres) {
				for (Boton b : this.botones) {
					if (b.rotulo.equals(n) || n.endsWith("…") && b.rotulo.startsWith(n.substring(0, n.length() - 1))) {
						return b;
					}
				}
			}
			return null;
		}
	}

	/** Si es la misma ventana. En Bedrock, sus pestañas van en el título, después del guion. */
	private static boolean mismo(String a, String b) {
		String x = igualar(a), y = igualar(b);
		return x.equals(y) || x.contains(" - ") && y.contains(" - ") && x.split(" - ")[0].equals(y.split(" - ")[0]);
	}

	private static String igualar(String s) {
		// En Bedrock, delante del título va cómo se dibuja, que cambia con lo que lleve dentro.
		return s.replaceFirst("^[a-z]+:[^.]*\\.(textures/\\S*?_{2,})?", "").replaceAll("\\d[\\d.,:]*", "#").replaceAll("\\s+", " ").strip();
	}

	/** Lo que se lee, sin colores ni letras de dibujo. */
	private static String limpio(String s) {
		return s.replaceAll("§.", "").replaceAll("[\\uE000-\\uF8FF\\u0000-\\u001F]", "").replaceAll("\\p{Cs}", "").replaceAll("\\s+", " ").strip();
	}

	private <T> T alli(Supplier<T> que) {
		CompletableFuture<T> f = new CompletableFuture<>();
		this.servidor.execute(() -> {
			try {
				f.complete(que.get());
			} catch (Throwable e) {
				f.completeExceptionally(e);
			}
		});
		return f.join();
	}

	private void alli(Runnable que) {
		this.alli(() -> {
			que.run();
			return null;
		});
	}

	private void espera(int tics) {
		int hasta = this.servidor.getTickCount() + tics;
		while (this.servidor.getTickCount() < hasta) {
			try {
				Thread.sleep(0, 200_000);
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	private void entrar() throws ReflectiveOperationException {
		UUID id = this.modo == Modo.TACTIL ? new UUID(0, 987654321L) : UUID.nameUUIDFromBytes("OfflinePlayer:Prueba_Volver".getBytes(StandardCharsets.UTF_8));
		GameProfile perfil = new GameProfile(id, this.modo == Modo.TACTIL ? ".Prueba_Volver" : "Prueba_Volver");
		try {
			// LuckPerms expulsa a quien no ha pasado por la entrada.
			Object permisos = Class.forName("net.luckperms.api.LuckPermsProvider").getMethod("get").invoke(null);
			Object cuentas = Class.forName("net.luckperms.api.LuckPerms").getMethod("getUserManager").invoke(permisos);
			((CompletableFuture<?>) Class.forName("net.luckperms.api.model.user.UserManager").getMethod("loadUser", UUID.class).invoke(cuentas, id)).join();
		} catch (ClassNotFoundException e) {
			CalvosCraft.LOG.info("VOLVER: sin LuckPerms");
		}
		if (this.modo == Modo.TACTIL) {
			Formularios.Emisor antes = Formularios.emisor;
			Formularios.emisor = new Fingido(antes, id);
		}
		this.alli(() -> {
			ClientInformation datos = new ClientInformation("es_es", 4, ChatVisiblity.FULL, true, 127, HumanoidArm.RIGHT, false, true, ParticleStatus.ALL);
			this.j = new ServerPlayer(this.servidor, this.servidor.overworld(), perfil, datos);
			Connection conexion = new Connection(PacketFlow.SERVERBOUND);
			this.red = new EmbeddedChannel(conexion);
			this.servidor.getPlayerList().placeNewPlayer(conexion, this.j, new CommonListenerCookie(perfil, 0, datos, false));
			this.servidor.getConnection().getConnections().add(conexion);
			((PacketContextProvider) conexion).getPacketContext().set((PacketContext.Key<RegistryAccess>) PacketContext.REGISTRY_ACCESS, this.servidor.registryAccess()); // Al entrar de verdad lo pone la red.
			try {
				Method entra = Class.forName("xyz.nikitacartes.easyauth.interfaces.PlayerAuth").getMethod("easyAuth$setAuthenticated", boolean.class);
				entra.invoke(this.j, true);
			} catch (ReflectiveOperationException e) {
				CalvosCraft.LOG.info("VOLVER: sin EasyAuth");
			}
			if (this.modo == Modo.CON) {
				// Solo estos dos: con los de «Amigos» o la ruleta, esas ventanas las dibuja el juego y aquí no se verían.
				List<Identifier> canales = List.of(Modpack.CANAL.id(), PantallaPayload.TYPE.id());
				try {
					var oyente = ServerNetworkingImpl.getAddon(this.j.connection);
					Method m = oyente.getClass().getSuperclass().getDeclaredMethod("register", List.class);
					m.setAccessible(true);
					m.invoke(oyente, canales);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
				// PolymerResourcePackUtils.setPlayerStatus falla en la 0.18.8: lo guarda la conexión, no quien la atiende.
				((CommonConnectionExt) conexion).polymerCommon$setResourcePack(PolymerResourcePackUtils.getMainUuid(), true);
			}
			this.preparar();
		});
		this.espera(40);
		this.alli(() -> {
			Gson g = new Gson();
			this.cuenta = g.toJson(Parcelas.cuenta(this.j.getUUID()));
		});
	}

	/** De todo un poco, para que haya algo que ver en cada menú. */
	private void preparar() {
		UUID yo = this.j.getUUID();
		Parcelas.recordar(yo, this.j.getGameProfile().name());
		List<UUID> amigos = new ArrayList<>();
		for (String n : List.of("Amiga_Uno", "Amigo_Dos")) {
			UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + n).getBytes(StandardCharsets.UTF_8));
			Parcelas.recordar(id, n);
			Parcelas.cambiar(id, c -> c.amistades.add(yo));
			amigos.add(id);
		}
		Parcelas.cambiar(yo, c -> {
			c.monedas = 900_000;
			c.amistades.addAll(amigos);
			c.activo = 100_000;
			c.alta = 1;
		});
		for (Plano.Parcela p : Plano.PARCELAS) {
			if (Parcelas.de(yo).size() < 2 && Parcelas.libre(p) && Obras.disponible(p)) {
				Parcelas.asignar(p, yo);
			}
		}
	}

	private void salir() {
		this.alli(() -> this.servidor.getPlayerList().remove(this.j));
		if (Formularios.emisor instanceof Fingido f) {
			Formularios.emisor = f.antes;
		}
	}

	/** Como si acabara de llegar a la plaza, sin nada delante y con lo mismo que al empezar. */
	private void deNuevo() {
		this.alli(() -> {
			if (Contrarreloj.corre(this.j)) {
				Contrarreloj.abandonar(this.j);
			}
			if (this.j.containerMenu != this.j.inventoryMenu) {
				this.j.closeContainer();
			}
			this.delante = null;
			Formularios.salir(this.j.getUUID());
			Mostrador.salir(this.j.getUUID());
			Parcelas.cambiar(this.j.getUUID(), c -> {
				Object antes = new Gson().fromJson(this.cuenta, c.getClass());
				for (Field f : c.getClass().getDeclaredFields()) {
					if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
						f.setAccessible(true);
						try {
							f.set(c, f.get(antes));
						} catch (IllegalAccessException e) {
							throw new IllegalStateException(e);
						}
					}
				}
			});
			this.j.setGameMode(GameType.SURVIVAL);
			this.j.setHealth(this.j.getMaxHealth());
			ServerLevel l = this.servidor.overworld();
			var p = l.getRespawnData().pos();
			this.j.teleportTo(l, p.getX() + 0.5, p.getY(), p.getZ() + 0.5, Set.of(), 0, 0, true);
		});
		this.espera(1);
		this.recoger();
		this.delante = null;
	}

	// ---- Lo que recibe ----

	private void recoger() {
		this.alli(() -> {
			Object o;
			while ((o = this.red.readOutbound()) != null) {
				this.recibir(o);
			}
		});
	}

	private void recibir(Object o) {
		switch (o) {
			case ClientboundBundlePacket b -> b.subPackets().forEach(this::recibir);
			case ClientboundShowDialogPacket d -> this.delante = d.dialog().value() instanceof MultiActionDialog m ? this.ventana(m) : null;
			case ClientboundKeepAlivePacket k -> this.red.writeInbound(new ServerboundKeepAlivePacket(k.getId()));
			case ClientboundPlayerPositionPacket p -> {
				var s = p.change().position();
				this.red.writeInbound(new ServerboundAcceptTeleportationPacket(p.id(), s.x, s.y, s.z, p.change().yRot(), p.change().xRot()));
			}
			case ClientboundClearDialogPacket d -> this.delante = this.delante != null && this.delante.cual instanceof MultiActionDialog ? null : this.delante;
			case ClientboundOpenScreenPacket m -> this.delante = this.menu(m);
			case ClientboundContainerClosePacket c -> this.delante = this.delante != null && this.delante.cual instanceof Integer ? null : this.delante;
			case ClientboundCustomPayloadPacket p when p.payload() instanceof PantallaPayload q -> this.delante = suya(q.cual());
			case ClientboundCustomPayloadPacket p when p.payload() instanceof MisAmigosPayload q -> this.delante = q.ventana() > 0 ? this.amigos(q) : this.delante;
			case ClientboundSystemChatPacket c -> this.dicho = c.content().getString();
			case ClientboundDisconnectPacket c -> this.dicho = "expulsada: " + c.reason().getString();
			default -> {
			}
		}
	}

	/** Una pantalla de su propio juego. */
	private static Pantalla suya(int cual) {
		return new Pantalla("la pantalla " + cual + " de su juego", "", List.of(), cual);
	}

	/** La de amigos la dibuja el modpack: el servidor solo le manda la lista. Aquí están los botones que abren otra ventana (cliente/AmigosPropio.java). */
	private Pantalla amigos(MisAmigosPayload p) {
		Map<String, String> ordenes = new LinkedHashMap<>();
		ordenes.put("Añadir un amigo", "amigos añadir");
		ordenes.put("Trae a un amigo", "amigos invitar");
		ordenes.put("Permisos", "parcela permisos");
		if (!p.fichas().isEmpty()) {
			UUID id = p.fichas().getFirst().id();
			ordenes.put("Enviarle monedas", "pagar " + id);
			ordenes.put("Enviarle un correo", "perfil correo " + id);
			ordenes.put("Invitar a jugar", "juegos invitar " + id + " ficha");
		}
		List<Boton> l = new ArrayList<>();
		ordenes.forEach((rotulo, orden) -> l.add(new Boton(rotulo, rotulo, () -> this.pulsar("ir", p.ventana(), orden))));
		if (p.vuelve()) {
			l.add(new Boton("Volver", "Volver", () -> this.pulsar("volver", p.ventana(), null)));
		}
		return new Pantalla("Amigos", "Amigos", l, p);
	}

	private void pulsar(String boton, int ventana, String orden) {
		CompoundTag t = new CompoundTag();
		t.putInt("_n", ventana);
		if (orden != null) {
			t.putString("_o", orden);
		}
		this.red.writeInbound(new ServerboundCustomClickActionPacket(Identifier.fromNamespaceAndPath(CalvosCraft.ID, boton), Optional.of(t)));
	}

	/** Lo que se pide desde cada pantalla de su juego: el inventario, Escape, las Opciones y el mapa (cliente/Pantallas.java). */
	private static final List<List<String>> DESDE = List.of(
		List.of("perfil titulos", "rango", "perfil auras", "calvomatica auras", "recetas"), List.of("perfil", "amigos", "novedades", "ayuda"), List.of("perfil notificaciones"), List.of("juegos invitar Amiga_Uno", "tumba")
	);

	private void desdeSuJuego() {
		for (int cual = 0; cual < DESDE.size(); cual++) {
			int esta = cual;
			for (String orden : DESDE.get(cual)) {
				Raiz r = new Raiz("pantalla " + cual + ": /" + orden, q -> this.red.writeInbound(new ServerboundCustomPayloadPacket(new DesdePayload(esta, orden))));
				Pantalla w = this.abrir(r);
				if (w != null) {
					this.comprobar(new Camino(r, List.of(orden), List.of(suya(cual), w)), null, suya(cual), w);
				}
			}
		}
	}

	private Pantalla ventana(MultiActionDialog d) {
		List<Boton> l = new ArrayList<>();
		List<ActionButton> todos = new ArrayList<>(d.actions());
		d.exitAction().ifPresent(todos::add);
		for (ActionButton b : todos) {
			String rotulo = limpio(b.button().label().getString());
			if (rotulo.isEmpty() && b.action().isEmpty()) {
				continue;
			}
			Map<String, Action.ValueGetter> valores = new HashMap<>();
			d.common().inputs().forEach(i -> valores.put(i.key(), Action.ValueGetter.of("a")));
			Optional<ClickEvent> que = b.action().flatMap(a -> a.createAction(valores));
			l.add(new Boton(rotulo, igualar(rotulo) + "|" + igualar(nombres(que.map(Object::toString).orElse(""))), () -> {
				if (d.common().afterAction() == DialogAction.CLOSE || que.isEmpty()) {
					this.delante = null;
				}
				switch (que.orElse(null)) {
					case ClickEvent.RunCommand c -> this.red.writeInbound(new ServerboundChatCommandPacket(c.command().startsWith("/") ? c.command().substring(1) : c.command()));
					case ClickEvent.Custom c -> this.red.writeInbound(new ServerboundCustomClickActionPacket(c.id(), c.payload()));
					case null, default -> {
					}
				}
			}));
		}
		String titulo = limpio(d.common().title().getString()), marca = String.valueOf(d.common().title().getStyle().getInsertion());
		return new Pantalla(marca.contains("perfil=") ? "Mi perfil" : titulo, titulo, l, d); // Sus pestañas son la misma ventana.
	}

	/** Los nombres de jugadores no distinguen un botón de otro. */
	private static String nombres(String orden) {
		return orden.replaceAll("[0-9a-f]{8}-[0-9a-f-]{27}", "#").replaceAll("\\b\\.?(Amiga_Uno|Amigo_Dos|Prueba_\\w+)\\b", "@").replaceAll("n:\\d+", "n").replaceAll("numero\\W+\\d+", "n");
	}

	private Pantalla menu(ClientboundOpenScreenPacket m) {
		var abierto = this.j.containerMenu;
		List<Boton> l = new ArrayList<>();
		String sitio = BuiltInRegistries.MENU.getKey(m.getType()).getPath();
		if (abierto instanceof Botonera b) {
			sitio = b.getClass().getName().replaceAll("^.*\\.", "").replaceAll("\\$\\d+$", "");
			Map<Object, Integer> vistos = new IdentityHashMap<>();
			for (int n : new TreeSet<>(b.acciones.keySet())) {
				Consumer<ServerPlayer> accion = b.acciones.get(n);
				if (vistos.put(accion, n) != null) {
					continue;
				}
				ItemStack i = b.slots.get(n).getItem();
				String rotulo = limpio(i.getOrDefault(DataComponents.ITEM_NAME, i.getHoverName()).getString());
				l.add(new Boton(rotulo, igualar(nombres(rotulo)), () -> {
					if (this.j.containerMenu == b) {
						b.clicked(n, 0, ContainerInput.PICKUP, this.j);
					}
				}));
			}
		} else if (abierto.containerId == m.getContainerId()) {
			sitio = abierto.getClass().getName().replaceAll("^.*\\.", "");
		}
		return new Pantalla(sitio, limpio(m.getTitle().getString()), l, m.getContainerId());
	}

	/** Bedrock: los formularios no se mandan, se guardan para contestarlos. */
	private final class Fingido implements Formularios.Emisor {
		private final Formularios.Emisor antes;
		private final UUID yo;

		private Fingido(Formularios.Emisor antes, UUID yo) {
			this.antes = antes;
			this.yo = yo;
		}

		@Override
		public boolean lista(UUID quien, String titulo, String texto, List<String[]> botones, IntConsumer alContestar) {
			if (!quien.equals(this.yo)) {
				return this.antes != null && this.antes.lista(quien, titulo, texto, botones, alContestar);
			}
			List<Boton> l = new ArrayList<>();
			for (int n = 0; n < botones.size(); n++) {
				int cual = n;
				String rotulo = limpio(botones.get(n)[0].replaceAll("§r(?=.)", "\n").strip()).strip();
				if (!rotulo.replaceAll("[^\\p{L}]", "").isBlank() && rotulo.length() > 2) {
					l.add(new Boton(corto(rotulo), igualar(nombres(rotulo)), () -> {
						PruebaVolver.this.delante = null;
						alContestar.accept(cual);
					}));
				}
			}
			// Como los manda FormulariosGeyser: con los «%» dobles. Los campos de medida fija cuentan con ello.
			PruebaVolver.this.formulario = Map.of("titulo", titulo.replace("%", "%%"), "texto", texto.replace("%", "%%"), "botones", botones.stream().map(b -> new String[] {b[0].replace("%", "%%"), b[1]}).toList());
			PruebaVolver.this.delante = new Pantalla(titulo.startsWith("perfil:") ? "Mi perfil" : corto(limpio(titulo)), limpio(titulo), l, "formulario");
			return true;
		}

		/** Si lleva campos delante, lo que se lee va al final. */
		private static String corto(String s) {
			return s.contains("Volver") && s.replaceAll("[^\\p{L}]", "").endsWith("Volver") ? "Volver" : s;
		}

		@Override
		public boolean casillas(UUID quien, String titulo, String texto, List<String> nombres, List<String> escritos, Consumer<List<String>> alContestar) {
			if (!quien.equals(this.yo)) {
				return this.antes != null && this.antes.casillas(quien, titulo, texto, nombres, escritos, alContestar);
			}
			List<Map<String, String>> campos = new ArrayList<>(List.of(Map.of("tipo", "label", "texto", texto)));
			for (int n = 0; n < nombres.size(); n++) {
				campos.add(Map.of("tipo", "input", "texto", nombres.get(n), "valor", escritos.size() > n && escritos.get(n) != null ? escritos.get(n) : ""));
			}
			PruebaVolver.this.formulario = Map.of("titulo", titulo, "casillas", campos);
			PruebaVolver.this.delante = new Pantalla("casillas: " + limpio(titulo), limpio(titulo), List.of(new Boton("Enviar", "Enviar", () -> {
				PruebaVolver.this.delante = null;
				alContestar.accept(nombres.stream().map(n -> "a").toList());
			}), new Boton("✕", "✕", () -> {
				PruebaVolver.this.delante = null;
				alContestar.accept(null);
			})), "casillas");
			return true;
		}

		@Override
		public String traducir(UUID quien, String clave) {
			return LETRAS.get(clave); // Lo demás ya lo busca Formularios.
		}
	}

	/** Los dibujos que el servidor de verdad le da a la extensión de Bedrock: la moneda, lo hecho, los avisos... */
	private static final Map<String, String> LETRAS = letras();

	private static Map<String, String> letras() {
		try (InputStream e = CalvosCraft.class.getResourceAsStream("/calvoscraft/letras_bedrock.json")) {
			return new Gson().fromJson(new String(e.readAllBytes(), StandardCharsets.UTF_8), new TypeToken<Map<String, String>>() {
			}.getType());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	// ---- El recorrido ----

	private record Raiz(String nombre, Consumer<ServerPlayer> abrir) {
	}

	/** Lo que se ha pulsado para llegar: la raíz y, de cada paso, qué botón y cuál de los iguales. */
	private record Camino(Raiz raiz, List<String> pasos, List<Pantalla> pantallas) {
		Camino y(String paso, Pantalla p) {
			List<String> l = new ArrayList<>(this.pasos);
			l.add(paso);
			List<Pantalla> t = new ArrayList<>(this.pantallas);
			t.add(p);
			return new Camino(this.raiz, l, t);
		}

		String texto() {
			StringBuilder s = new StringBuilder(this.raiz.nombre);
			for (String p : this.pasos) {
				s.append(" › ").append(p.replaceAll("\\|.*", ""));
			}
			return s.toString();
		}
	}

	/** Un jugador no escribe tan deprisa, y el servidor lo echaría. */
	private void calmar() {
		for (String cual : List.of("chatSpamThrottler", "commandSpamThrottler")) {
			try {
				Field f = ServerGamePacketListenerImpl.class.getDeclaredField(cual);
				f.setAccessible(true);
				Object freno = f.get(this.j.connection);
				Field n = freno.getClass().getDeclaredField("count");
				n.setAccessible(true);
				n.setInt(freno, 0);
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	/** Hace algo y espera a ver qué sale. Lo que se pregunta fuera (una skin, una canción) tarda más. */
	private Pantalla hacer(Runnable que) {
		this.alli(() -> {
			this.dicho = "";
			this.calmar();
			try {
				que.run();
			} catch (RuntimeException e) { // Un fallo de ese menú no detiene la prueba: queda apuntado.
				CalvosCraft.LOG.warn("VOLVER: falla algo al pulsar o al abrir", e);
			}
		});
		for (int n = 0; n < 6; n++) {
			this.espera(n < 2 ? 1 : 3);
			this.recoger();
			if (this.delante != null && n > 0) {
				break;
			}
		}
		return this.delante;
	}

	/** Algo la ha echado del servidor: vuelve a entrar. @param tras lo último que se hizo */
	private void volverAEntrar(String tras) {
		if (this.red.isOpen() && this.servidor.getPlayerList().getPlayer(this.j.getUUID()) == this.j) {
			return;
		}
		CalvosCraft.LOG.warn("VOLVER: fuera del servidor tras {}", tras);
		try {
			this.salir();
			this.entrar();
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private Pantalla abrir(Raiz r) {
		this.deNuevo();
		Pantalla p = this.hacer(() -> r.abrir.accept(this.j));
		this.volverAEntrar(r.nombre);
		return p;
	}

	private static String paso(Pantalla p, Boton b) {
		int n = 0;
		for (Boton otro : p.botones) {
			if (otro == b) {
				return b.clave + "|" + n;
			}
			n += otro.clave.equals(b.clave) ? 1 : 0;
		}
		return b.clave + "|0";
	}

	private static Boton buscar(Pantalla p, String paso) {
		if (p == null) {
			return null;
		}
		for (Boton b : p.botones) {
			if (paso(p, b).equals(paso)) {
				return b;
			}
		}
		return null;
	}

	/** Repite el camino desde el principio. @return lo que queda delante, o null si ya no se puede */
	private Pantalla repetir(Camino c) {
		Pantalla p = this.abrir(c.raiz);
		for (String paso : c.pasos) {
			Boton b = buscar(p, paso);
			if (b == null) {
				return null;
			}
			p = this.hacer(b.pulsar);
		}
		return p;
	}

	private List<Raiz> raices() {
		List<Raiz> l = new ArrayList<>();
		Set<String> ordenes = new TreeSet<>();
		this.alli(() -> {
			CommandSourceStack yo = this.j.createCommandSourceStack();
			for (CommandNode<CommandSourceStack> n : this.servidor.getCommands().getDispatcher().getRoot().getChildren()) {
				if (n instanceof LiteralCommandNode<?> && !FUERA.contains(n.getName())) {
					literales(n, "", yo, ordenes, 0);
				}
			}
		});
		for (String o : ordenes) {
			l.add(new Raiz("/" + o, q -> this.red.writeInbound(new ServerboundChatCommandPacket(o))));
		}
		try {
			Field f = Mostrador.class.getDeclaredField("PUESTOS");
			f.setAccessible(true);
			for (Object clave : ((Map<?, ?>) f.get(null)).keySet()) {
				l.add(new Raiz("puesto " + clave, q -> Mostrador.abrir(q, (String) clave)));
			}
			this.delMundo(l);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		return l;
	}

	/** Las que se abren al tocar un bloque o a un vecino, o en mitad de algo: ninguna orden lleva a ellas. */
	private void delMundo(List<Raiz> l) throws ReflectiveOperationException {
		l.add(new Raiz("toca carrera", MenuCarrera::abrir));
		l.add(new Raiz("toca calvomatica", q -> { // Junto a la máquina: desde lejos no se tira.
			q.snapTo(-6, 75, -4.5, 90, 0);
			Calvomatica.abrir(q);
		}));
		l.add(new Raiz("toca muebles", q -> { // Solo se abren en el modo creativo.
			q.setGameMode(GameType.CREATIVE);
			MenuMuebles.abrir(q, "");
		}));
		l.add(new Raiz("toca poste", q -> MenuPostes.abrir(q, Postes.TODOS.getFirst())));
		l.add(new Raiz("toca ivy", MenuIvy::abrir));
		Field f = Misiones.class.getDeclaredField("HISTORIAS");
		f.setAccessible(true);
		for (Object quien : ((Map<?, ?>) f.get(null)).keySet()) {
			l.add(new Raiz("toca vecino " + quien, q -> MenuMisiones.abrir(q, (String) quien)));
		}
		l.add(new Raiz("toca tumba", q -> MenuTumba.abrir(q, tumba(q, 0), false, false)));
		l.add(new Raiz("toca tumba lejos", q -> MenuTumba.abrir(q, tumba(q, 300), false, false)));
		l.add(new Raiz("toca taller", q -> {
			gastado(q);
			MenuTaller.abrir(q);
		}));
		l.add(new Raiz("toca buzon", q -> {
			paquetes(q);
			MenuBuzon.abrir(q);
		}));
		l.add(new Raiz("toca cartel", q -> {
			buscados(q);
			MenuSeBusca.abrir(q);
		}));
		l.add(new Raiz("toca base suya", q -> MenuBase.base(q, bases(q).getFirst())));
		l.add(new Raiz("toca torreta", q -> {
			Bases.Base b = bases(q).getFirst();
			MenuBase.torreta(q, b, b.torretas.getFirst());
		}));
		l.add(new Raiz("toca bases", q -> {
			bases(q);
			MenuBase.todas(q);
		}));
		l.add(new Raiz("toca base ajena", q -> Pirateo.menu(q, bases(q).getFirst())));
		l.add(new Raiz("toca botin", PruebaVolver::botin));
	}

	/** Lo que lleva alguien que juega de verdad: gastado, casi roto, nuevo y con encantamientos. */
	private static void gastado(ServerPlayer j) {
		List<ItemStack> lleva = List.of(new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.NETHERITE_AXE), new ItemStack(Items.SHEARS));
		var encantos = j.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
		lleva.get(0).setDamageValue(900);
		lleva.get(0).enchant(encantos.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY), 3);
		lleva.get(0).enchant(encantos.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING), 3);
		lleva.get(1).setDamageValue(240);
		lleva.get(3).setDamageValue(200);
		for (int i = 0; i < lleva.size(); i++) {
			j.getInventory().setItem(i, lleva.get(i));
		}
		ItemStack peto = new ItemStack(Items.DIAMOND_CHESTPLATE);
		peto.setDamageValue(300);
		peto.enchant(encantos.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION), 4);
		j.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, peto);
	}

	private static UUID conocido(String nombre) {
		UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + nombre).getBytes(StandardCharsets.UTF_8));
		Parcelas.recordar(id, nombre);
		return id;
	}

	/** Dos paquetes por recoger, de dos jugadores. */
	private static void paquetes(ServerPlayer j) {
		try {
			Field f = Paqueteria.class.getDeclaredField("datos");
			f.setAccessible(true);
			Field g = f.get(null).getClass().getDeclaredField("paquetes");
			g.setAccessible(true);
			@SuppressWarnings("unchecked")
			List<Paqueteria.Paquete> todos = (List<Paqueteria.Paquete>) g.get(f.get(null));
			todos.removeIf(p -> p.para.equals(j.getUUID()));
			Method poner = Paqueteria.Objeto.class.getDeclaredMethod("poner", ItemStack.class);
			poner.setAccessible(true);
			List<List<ItemStack>> van = List.of(List.of(new ItemStack(Items.DIAMOND, 12), new ItemStack(Items.GOLDEN_APPLE, 3), new ItemStack(Items.OAK_LOG, 64)), List.of(new ItemStack(Items.DIAMOND_SWORD)));
			for (int i = 0; i < van.size(); i++) {
				Paqueteria.Paquete p = new Paqueteria.Paquete();
				p.numero = 900 + i;
				p.de = conocido(i == 0 ? "Amiga_Uno" : "Amigo_Dos");
				p.para = j.getUUID();
				p.enviado = System.currentTimeMillis() - 7_200_000L * (i + 1);
				for (ItemStack que : van.get(i)) {
					Paqueteria.Objeto o = new Paqueteria.Objeto();
					o.cuantos = que.getCount();
					poner.invoke(o, que);
					p.objetos.add(o);
				}
				todos.add(p);
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Dos a los que se busca: a uno, pagado entre tres; a otro, por poco. */
	private static void buscados(ServerPlayer j) {
		List<UUID> quienes = List.of(conocido("Amiga_Uno"), conocido("Amigo_Dos"), conocido("Tercera_Persona"));
		for (int i = 0; i < 2; i++) {
			SeBusca.Cartel c = new SeBusca.Cartel();
			c.ofertas.add(new SeBusca.Oferta(quienes.get(1 - i), i == 0 ? 500 : 50, Economia.hoy() - 2));
			if (i == 0) {
				c.ofertas.add(new SeBusca.Oferta(quienes.get(2), 200, Economia.hoy()));
				c.ofertas.add(new SeBusca.Oferta(j.getUUID(), 200, Economia.hoy()));
			}
			Parcelas.cambiar(quienes.get(i), cuenta -> cuenta.cartel = c);
		}
	}

	/** El cofre de una base que se acaba de piratear. */
	private static void botin(ServerPlayer j) {
		try {
			Bases.Base b = bases(j).getFirst();
			Field f = Pirateo.class.getDeclaredField("ASALTOS");
			f.setAccessible(true);
			var nuevo = Class.forName(Pirateo.class.getName() + "$Asalto").getDeclaredConstructor();
			nuevo.setAccessible(true);
			Object a = nuevo.newInstance();
			for (var par : Map.of("pirata", j.getUUID(), "nombre", "Hugo", "hasta", j.level().getServer().getTickCount() + 2_000_000).entrySet()) {
				Field g = a.getClass().getDeclaredField(par.getKey());
				g.setAccessible(true);
				g.set(a, par.getValue());
			}
			@SuppressWarnings("unchecked")
			Map<Bases.Base, Object> todos = (Map<Bases.Base, Object>) f.get(null);
			todos.clear();
			todos.put(b, a);
			var sitio = j.blockPosition().above(6);
			j.level().setBlockAndUpdate(sitio, net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
			var cofre = (net.minecraft.world.Container) j.level().getBlockEntity(sitio);
			ItemStack caja = new ItemStack(Items.SHULKER_BOX);
			caja.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 5))));
			List<ItemStack> hay = List.of(new ItemStack(Items.DIAMOND, 12), new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.GOLDEN_APPLE, 3), new ItemStack(Items.DIAMOND_SWORD), caja, new ItemStack(Items.BREAD, 20), new ItemStack(Items.ENDER_PEARL, 7));
			for (int i = 0; i < hay.size(); i++) {
				cofre.setItem(i * 2, hay.get(i));
			}
			var abre = Class.forName(Pirateo.class.getName() + "$Saqueo").getDeclaredConstructors()[0];
			abre.setAccessible(true);
			Botonera.mostrar(j, "Elige el botín", (id, inventario) -> {
				try {
					return (Botonera) abre.newInstance(id, inventario, j, b, sitio);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			});
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Una tumba con de todo, a esa distancia de quien la abre. */
	private static Grave tumba(ServerPlayer j, int lejos) {
		List<PositionedItemStack> cosas = new ArrayList<>();
		List<ItemStack> lleva = List.of(new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.BREAD, 24), new ItemStack(Items.OAK_LOG, 64), new ItemStack(Items.TORCH, 40), new ItemStack(Items.IRON_CHESTPLATE));
		for (int i = 0; i < lleva.size(); i++) {
			cosas.add(new PositionedItemStack(lleva.get(i), i == 4 ? 38 : i * 7, VanillaInventoryMask.INSTANCE, null, Set.of()));
		}
		Grave g = Grave.createBlock(j, j.level().dimension().identifier(), j.blockPosition().east(lejos), 120, Component.literal("se ha caído"), List.of(), cosas, 0);
		GraveManager.INSTANCE.add(g);
		return g;
	}

	/** Dos bases en el mundo libre, con dos torretas en la primera. Solo los datos: no hay nada colocado. */
	private static List<Bases.Base> bases(ServerPlayer j) {
		try {
			Method m = Bases.class.getDeclaredMethod("cuenta", UUID.class);
			m.setAccessible(true);
			Bases.Dueno d = (Bases.Dueno) m.invoke(null, j.getUUID());
			d.atriles = 3;
			d.torretas = 3;
			d.flechas = 40;
			d.piratas = 2;
			d.desde = 1;
			d.bases.clear();
			for (int i = 0; i < 2; i++) {
				Bases.Base b = new Bases.Base();
				b.x = b.z = 3000 + 400 * i;
				b.y = 80;
				b.dueno = j.getUUID();
				for (int k = 0; k < 2 - 2 * i; k++) {
					Bases.Torreta t = new Bases.Torreta();
					t.x = b.x + 6 * k + 4;
					t.y = 80;
					t.z = b.z;
					b.torretas.add(t);
				}
				d.bases.add(b);
			}
			return d.bases;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Las órdenes nuestras que no piden nada más que escribirlas. */
	private static void literales(CommandNode<CommandSourceStack> n, String antes, CommandSourceStack yo, Set<String> todas, int hondo) {
		if (!n.canUse(yo)) {
			return;
		}
		String orden = antes + n.getName();
		if (n.getCommand() != null && n.getCommand().getClass().getName().startsWith("gg.calvos.craft")) {
			todas.add(orden);
		}
		if (hondo < 3) {
			for (CommandNode<CommandSourceStack> h : n.getChildren()) {
				if (h instanceof LiteralCommandNode<?>) {
					literales(h, orden + " ", yo, todas, hondo + 1);
				}
			}
		}
	}

	/** @param camino una orden, «puesto CLAVE» o «toca …» y, separados por «>», los botones que hay que pulsar después, por cómo empiezan */
	private void dibujar(String camino) throws ReflectiveOperationException, java.io.IOException {
		this.entrar();
		try {
			String[] pasos = camino.split(" *> *");
			Pantalla p = this.abrir(this.raices().stream().filter(r -> r.nombre.equals(pasos[0])).findFirst().orElse(new Raiz(pasos[0], q -> this.red.writeInbound(new ServerboundChatCommandPacket(pasos[0])))));
			for (int n = 1; n < pasos.length && p != null; n++) {
				String rotulo = pasos[n];
				Boton b = p.botones.stream().filter(q -> q.rotulo.contains(rotulo)).findFirst().orElse(null);
				CalvosCraft.LOG.info("VOLVER: en {}: {}", describe(p), b == null ? "no está «" + pasos[n] + "» entre " + p.rotulos() : b.rotulo);
				p = b == null ? p : this.hacer(b.pulsar);
			}
			CalvosCraft.LOG.info("VOLVER: se ve {}", describe(p));
			Files.writeString(Path.of("formulario.json"), new Gson().toJson(this.formulario), StandardCharsets.UTF_8);
		} finally {
			this.salir();
		}
	}

	/** @param n cuál es de todas, para repartirlas entre varios servidores */
	private boolean entra(String raiz, int n) {
		if (this.solo.matches("\\d/\\d")) {
			return !raiz.startsWith("/recetas") && n % (this.solo.charAt(2) - '0') == this.solo.charAt(0) - '1';
		}
		return this.solo.startsWith("-") ? !raiz.startsWith(this.solo.substring(1)) : raiz.startsWith(this.solo);
	}

	private void recorrer() throws ReflectiveOperationException {
		this.entrar();
		try {
			Deque<Camino> cola = new ArrayDeque<>();
			Set<String> vistas = new HashSet<>();
			Map<String, Integer> porSitio = new HashMap<>();
			int raices = 0, n = 0;
			for (Raiz r : this.raices()) {
				if (!this.entra(r.nombre, n++)) {
					continue;
				}
				Pantalla p = this.abrir(r);
				if (p == null) {
					CalvosCraft.LOG.info("VOLVER: {} no abre nada: {}", r.nombre, this.dicho);
					continue;
				}
				raices++;
				this.guardar(r.nombre);
				this.anotar("RAIZ", new Camino(r, List.of(), List.of()), null, p, "");
				if (vistas.add(p.firma())) {
					cola.add(new Camino(r, List.of(), List.of(p)));
				}
			}
			CalvosCraft.LOG.info("VOLVER: {}, {} entradas", this.modo.nombre, raices);
			if (this.modo == Modo.CON && "pantalla".startsWith(this.solo)) {
				CalvosCraft.LOG.info("VOLVER: pantalla {}", ServerPlayNetworking.canSend(this.j, PantallaPayload.TYPE));
				this.desdeSuJuego();
			}
			while (!cola.isEmpty()) {
				this.explorar(cola.poll(), cola, vistas, porSitio);
			}
			CalvosCraft.LOG.info("VOLVER: {}: {} ventanas distintas; {}", this.modo.nombre, vistas.size(), this.resumen);
			this.salida.flush();
		} finally {
			this.salir();
		}
	}

	/** Cada formulario distinto, una vez: cuentan sus botones y lo que se lee, sin las cifras. */
	/** Cuántos van guardados desde que se abrió el servidor: así varias pruebas seguidas no se pisan. */
	private static int numero;

	private void guardar(String camino) {
		if (this.modo != Modo.TACTIL || this.delante == null || this.formulario == null || !this.guardados.add(igualar(new Gson().toJson(this.formulario)))) {
			return;
		}
		Map<String, Object> f = new LinkedHashMap<>(Map.of("camino", camino));
		f.putAll(this.formulario);
		try {
			Path carpeta = Files.createDirectories(Path.of("formularios"));
			Files.writeString(carpeta.resolve(String.format("%04d.json", ++numero)), new Gson().toJson(f), StandardCharsets.UTF_8);
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static boolean sinSalida(Pantalla antes, Pantalla w) {
		List<String> eran = antes.botones.stream().map(b -> b.clave).toList();
		return w.botones.stream().noneMatch(b -> b.rotulo.equals("Volver") || eran.contains(b.clave)) && antes.botones.size() > 1 && w.botones.size() > 1;
	}

	private void explorar(Camino c, Deque<Camino> cola, Set<String> vistas, Map<String, Integer> porSitio) {
		Pantalla aqui = c.pantallas.getLast();
		Map<String, Integer> probados = new HashMap<>();
		for (Boton b : aqui.botones) {
			if (probados.merge(b.clave, 1, Integer::sum) > IGUALES || b.rotulo.equals("Volver") || b.rotulo.equals("Cerrar") || b.rotulo.equals("✕") || b.rotulo.isEmpty()) {
				continue;
			}
			String paso = paso(aqui, b);
			Pantalla antes = this.repetir(c);
			Boton ahora = buscar(antes, paso);
			if (ahora == null || !aqui.es(antes)) {
				this.anotar("INESTABLE", c, b, antes, "");
				continue;
			}
			Pantalla w = this.hacer(ahora.pulsar);
			if (w == null) {
				continue;
			}
			Camino nuevo = c.y(paso, w);
			this.guardar(nuevo.texto());
			boolean misma = mismo(w.sitio, aqui.sitio);
			if (!misma) {
				this.comprobar(nuevo, b, antes, w);
			} else if (sinSalida(antes, w)) {
				// Con el mismo título, pero es otra: el servidor la toma por la de antes y se queda sin «Volver».
				this.anotar("MISMO TÍTULO", nuevo, b, antes, describe(w));
			}
			// En Bedrock cada receta es una ventana con su título: son miles iguales, y con unas pocas basta.
			boolean receta = this.modo == Modo.TACTIL && w.sitio.contains("figura-recetas");
			if (nuevo.pasos.size() < HONDO && vistas.add(w.firma()) && porSitio.merge(receta ? "recetas" : igualar(w.sitio), 1, Integer::sum) <= (receta ? RECETAS : POR_SITIO)) {
				if (nuevo.pasos.size() < this.hondo) {
					cola.add(nuevo);
				}
			}
		}
	}

	/** Está en la ventana a la que lleva un botón: ¿regresa a la de antes? */
	private void comprobar(Camino c, Boton b, Pantalla antes, Pantalla w) {
		List<Pantalla> hasta = c.pantallas.subList(0, c.pantallas.size() - 1);
		// Lo que solo se preguntó ya está contestado: se regresa a la ventana desde la que se hizo la pregunta.
		int k = hasta.size() - 1;
		while (k >= 0 && hasta.get(k).pregunta()) {
			k--;
		}
		Pantalla previa = k < 0 ? null : k == hasta.size() - 1 ? antes : hasta.get(k);
		if (previa != null && previa != antes && mismo(previa.sitio, w.sitio)) {
			return; // Ya está en ella.
		}
		// Si es una en la que ya se había estado, vale también la que había antes de aquella.
		Pantalla origen = null;
		boolean estuvo = false;
		for (int i = 0; i < hasta.size() && !estuvo; i++) {
			estuvo = mismo(hasta.get(i).sitio, w.sitio);
			for (int n = i - 1; estuvo && n >= 0 && origen == null; n--) {
				origen = hasta.get(n).pregunta() ? null : hasta.get(n);
			}
		}
		// La misión que se abre desde una tienda vuelve con «Tienda», y una ventana de Bedrock en la que se escribe, con el aspa.
		Boton v = w.llamado("Volver", w.sitio.startsWith("MenuMisiones") ? "Tienda" : "Volver", w.cual.equals("casillas") ? "✕" : "Volver");
		Boton no = v != null ? null : w.llamado("Cancelar", "Ahora no", "No, …", "Más tarde");
		if (v == null && no == null) {
			boolean nada = previa == null || estuvo && origen == null;
			this.anotar(nada ? "BIEN" : "SIN VOLVER", c, b, w, nada ? "no hay a dónde regresar" : w.llamado("Cerrar") != null ? "solo «Cerrar»" : "ningún botón");
			return;
		}
		Pantalla l = this.hacer((v != null ? v : no).pulsar);
		boolean bien = previa == null ? l == null : previa.es(l) || origen != null && origen.es(l);
		this.anotar(bien ? "BIEN" : no != null && l == null ? "CANCELAR CIERRA" : "MAL", c, b, w, (no != null ? no.rotulo + ": " : "") + describe(l) + (estuvo ? " (ya había estado)" : ""));
	}

	private static String describe(Pantalla p) {
		return p == null ? "nada" : p.sitio + (p.titulo.equals(p.sitio) ? "" : " «" + p.titulo + "»");
	}

	private void anotar(String que, Camino c, Boton b, Pantalla w, String nota) {
		if (!que.equals("RAIZ")) {
			this.resumen.merge(que, 1, Integer::sum);
		}
		this.salida.println(String.join("\t", this.modo.name(), que, c.texto(), c.pantallas.size() > 1 ? c.pantallas.get(c.pantallas.size() - 2).sitio : "", b == null ? "" : b.rotulo, w == null ? "" : describe(w), nota));
	}
}
