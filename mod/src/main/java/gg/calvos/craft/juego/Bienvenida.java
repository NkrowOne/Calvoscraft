package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Obras;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Sala de espera de quien aún no ha iniciado sesión, y recibimiento de quien ya está dentro. */
public final class Bienvenida {
	private static final Set<UUID> RECIBIDOS = new HashSet<>();
	private static final Set<UUID> REANIMADOS = new HashSet<>();
	private static final JsonObject ESPERA = Boceto.json("espera.json");

	/** Lo que tarda en irse el logo. */
	private static final int LOGO = 90;
	/** Lo que se espera para lo que no corre prisa. */
	private static final int LUEGO = 5 * 60 * 20;
	private static final int SEMANA = 7;
	private static final long ESTRENO = 3 * 24 * 60 * 60_000L;
	/** En cuántas entradas recuerda Ivy que se le puede preguntar. */
	private static final int PRESENTACIONES = 3;
	private static final Map<UUID, Llegada> LLEGADAS = new HashMap<>();
	/** Hasta cuándo no se le cuenta nada más que pueda esperar. */
	private static final Map<UUID, Integer> CALMA = new HashMap<>();
	private static final int CALLADO = 2 * 60 * 20;

	/** Tarde: ya lleva minutos jugando, y una ventana lo interrumpiría. */
	private record Llegada(int cuando, boolean nuevo, boolean tarde) {
	}

	private Bienvenida() {
	}

	/** Coloca la azotea de espera la primera vez, y otra vez solo si el dibujo ha cambiado. */
	public static void crearLimbo(MinecraftServer servidor) {
		ServerLevel limbo = servidor.getLevel(CalvosCraft.LIMBO);
		if (limbo == null) {
			CalvosCraft.LOG.error("Falta la dimensión calvoscraft:limbo");
			return;
		}
		StructureTemplate azotea = servidor.getStructureTemplateManager().get(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "espera")).orElseThrow();
		String version = azotea.getSize().toShortString() + "/" + ESPERA.get("version").getAsString();
		if (Parcelas.salaDeEspera(version)) {
			return;
		}
		JsonArray o = ESPERA.getAsJsonArray("origen");
		BlockPos origen = new BlockPos(o.get(0).getAsInt(), o.get(1).getAsInt(), o.get(2).getAsInt());
		BlockPos esquina = new BlockPos(0, 64, 0).subtract(origen);
		// Dibujada mirando al norte; girada así, el logo queda al oeste, delante de la puesta de sol.
		StructurePlaceSettings giro = new StructurePlaceSettings().setRotation(Rotation.COUNTERCLOCKWISE_90).setRotationPivot(origen).setKnownShape(true);
		azotea.placeInWorld(limbo, esquina, esquina, giro, limbo.getRandom(), Block.UPDATE_CLIENTS);
		Parcelas.guardarSalaDeEspera(version);
	}

	/** A la azotea, mirando al logo. */
	static void alLimbo(ServerPlayer j) {
		ServerLevel limbo = CalvosCraft.servidor().getLevel(CalvosCraft.LIMBO);
		if (limbo != null) {
			j.teleportTo(limbo, 0.5, 65, 0.5, Set.<Relative>of(), 90, -6, true);
		}
	}

	/** Se comprueba cada segundo: EasyAuth saca del limbo cuando el jugador ya está identificado. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % 20 != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (!Sesion.iniciada(j)) {
				continue;
			}
			if (j.level().dimension() == CalvosCraft.LIMBO) {
				alSpawn(j);
			} else if (RECIBIDOS.add(j.getUUID())) {
				recibir(j);
			} else if (LLEGADAS.containsKey(j.getUUID()) && LLEGADAS.get(j.getUUID()).cuando <= servidor.getTickCount()) {
				segundoPaso(j, LLEGADAS.remove(j.getUUID()));
			}
			Recordatorio.tick(j);
		}
	}

	public static void salir(ServerPlayer j) {
		LLEGADAS.remove(j.getUUID());
		CALMA.remove(j.getUUID());
		Recordatorio.salir(j.getUUID());
		Consejos.salir(j.getUUID());
		if (RECIBIDOS.remove(j.getUUID())) {
			Discord.ivy("🔴 **" + j.getGameProfile().name() + "** se ha ido");
		}
	}

	public static void alSpawn(ServerPlayer j) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		BlockPos s = Plano.SPAWN;
		// Repartidos un poco: si dos llegan a la vez al mismo punto, se ven por dentro.
		double x = s.getX() + 0.5 + (j.getRandom().nextDouble() - 0.5) * 2.4, z = s.getZ() + 0.5 + (j.getRandom().nextDouble() - 0.5) * 1.6;
		j.teleportTo(nivel, x, s.getY(), z, Set.<Relative>of(), 180, -8, true);
	}

	/** Si aún no ha visto la bienvenida. */
	static boolean ocupada(ServerPlayer j) {
		Llegada l = LLEGADAS.get(j.getUUID());
		return !RECIBIDOS.contains(j.getUUID()) || l != null && l.nuevo;
	}

	/** Si está a punto de salir la ventana de la entrada, que taparía otra. */
	static boolean entrando(ServerPlayer j) {
		Llegada l = LLEGADAS.get(j.getUUID());
		return l != null && !l.tarde;
	}

	/** Acaba de entrar y ya ha leído, o va a leer, los avisos de la entrada. */
	static boolean reciente(ServerPlayer j) {
		return LLEGADAS.containsKey(j.getUUID()) || CALMA.getOrDefault(j.getUUID(), 0) > CalvosCraft.servidor().getTickCount();
	}

	/** Cuando el logo ya se ha ido: una sola cosa, y solo si hace falta. */
	private static void segundoPaso(ServerPlayer j, Llegada llegada) {
		if (Boolean.getBoolean("calvoscraft.sinVolumen") && j.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			j.sendSystemMessage(Texto.aviso("&c&lFalta el volumen /data. &fEl mundo se borrará en el próximo despliegue. Créalo en Skyway: Ajustes → Volúmenes."));
		}
		if (!Obras.estorbos().isEmpty() && j.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			j.sendSystemMessage(Texto.aviso("&fLa ampliación de la ciudad está en espera: hay construcciones de jugadores en su sitio. Consúltalas con &e/ampliacion&f."));
		}
		if (llegada.nuevo) {
			Ventanas.bienvenida(j);
			Novedades.conocer(j);
			LLEGADAS.put(j.getUUID(), new Llegada(CalvosCraft.servidor().getTickCount() + LUEGO, false, true));
			return;
		}
		if (Combate.enCombate(j)) {
			LLEGADAS.put(j.getUUID(), new Llegada(CalvosCraft.servidor().getTickCount() + LUEGO, false, true));
			return;
		}
		CALMA.put(j.getUUID(), CalvosCraft.servidor().getTickCount() + CALLADO);
		// Una sola cosa, por este orden: la ventana del modpack, las novedades, el evento de hoy, Ivy y los lugares nuevos. Lo que no sale espera a la próxima entrada.
		boolean instalar = reabrir(j) || !llegada.tarde && (avisarVersion(j) || ofrecerModpack(j));
		if (instalar) {
			Recordatorio.dejar(j);
		}
		boolean calla = !Notificaciones.quiere(j, Notificaciones.Tipo.ENTRADA);
		boolean dicho = instalar || calla || Novedades.avisar(j) || Consejos.evento(j) || Invitados.preguntar(j);
		boolean presentada = !dicho && Parcelas.cuenta(j.getUUID()).presentaciones < PRESENTACIONES;
		if (presentada) {
			Parcelas.cambiar(j.getUUID(), c -> c.presentaciones++);
			j.sendSystemMessage(Chat.vecino("ivy", Texto.de("&f¿Tienes dudas? Escribe &e\"/ivy\"&f y tu pregunta. ").append(Texto.propio("&d[Preguntar]", Ventanas.IVY, "&7Resuelvo cualquier duda sobre el servidor"))));
		}
		if (!Parcelas.cuenta(j.getUUID()).avisos.isEmpty()) {
			Parcelas.cuenta(j.getUUID()).avisos.forEach(a -> j.sendSystemMessage(Texto.aviso(a)));
			Parcelas.cambiar(j.getUUID(), c -> c.avisos.clear());
		}
		Paqueteria.alEntrar(j);
		Invitados.entregar(j);
		dicho = dicho || presentada || Descubre.avisar(j);
		Calvomatica.devolver(j);
		Suerte.devolver(j);
		if (Parcelas.cuenta(j.getUUID()).ventas > 0) {
			Notificaciones.decir(j, Notificaciones.Tipo.VENTAS, Texto.aviso("&fTus ventas en el Mercado: &e+¤" + Parcelas.cuenta(j.getUUID()).ventas));
			Parcelas.cambiar(j.getUUID(), c -> c.ventas = 0);
		} else if (dicho && !presentada && !calla) {
			return;
		} else if (recordarModpack(j)) {
			Recordatorio.dejar(j);
		} else if (!dicho) {
			Consejos.consejo(j, Economia.pendiente(j.getUUID())); // El regalo de hoy lo dice después el recordatorio.
		}
	}

	/** Con el launcher y un modpack viejo: el juego seguía abierto cuando salió la actualización. Se repite en cada entrada, hasta que lo reabra. */
	private static boolean reabrir(ServerPlayer j) {
		if (Modpack.de(j) != Modpack.Estado.VIEJO || !Acceso.conLauncher(j)) {
			return false;
		}
		j.sendSystemMessage(Texto.aviso("&fHay una actualización. Cierra el juego y ábrelo otra vez con &bCalvosCraft Launcher&f: se instalará sola."));
		return true;
	}

	/** Al entrar con un modpack viejo, una ventana la primera vez con cada versión. Con el launcher no hace falta: se actualiza solo al pulsar «Jugar». */
	private static boolean avisarVersion(ServerPlayer j) {
		if (Modpack.de(j) == Modpack.Estado.VIEJO && !Acceso.conLauncher(j) && !Modpack.VERSION.equals(Parcelas.cuenta(j.getUUID()).modpack) && j.containerMenu == j.inventoryMenu) {
			anotarModpack(j);
			Ventanas.versionNueva(j);
			return true;
		}
		return false;
	}

	/** A quien juega en Java sin nuestros mods, una ventana una sola vez. Quien acaba de llegar tiene el botón en la bienvenida, y la ventana espera a su siguiente entrada. */
	private static boolean ofrecerModpack(ServerPlayer j) {
		if (regaloAntes(j)) {
			return false;
		}
		if (Modpack.de(j) == Modpack.Estado.NO && !Parcelas.cuenta(j.getUUID()).sinModpack && j.containerMenu == j.inventoryMenu) {
			anotarModpack(j); // La línea del chat, dentro de una semana.
			Ventanas.sinModpack(j, false);
			return true;
		}
		return false;
	}

	/** En sus tres primeros días, mientras no haya recogido el regalo, no se le habla del modpack: taparía el recordatorio de ese regalo. */
	private static boolean regaloAntes(ServerPlayer j) {
		return Economia.pendiente(j.getUUID()) && System.currentTimeMillis() - Antiguedad.alta(j.getUUID()) < ESTRENO;
	}

	static void anotarModpack(ServerPlayer j) {
		Parcelas.cambiar(j.getUUID(), c -> {
			c.modpack = Modpack.VERSION;
			c.diaModpack = Economia.hoy();
		});
	}

	/** A quien le falta el modpack o lo lleva viejo: una línea con su botón, como mucho una vez por semana o por versión. */
	static boolean recordarModpack(ServerPlayer j) {
		Modpack.Estado estado = Modpack.de(j);
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		if (estado == Modpack.Estado.AL_DIA || estado == Modpack.Estado.NO_PUEDE || Acceso.conLauncher(j) || estado == Modpack.Estado.NO && regaloAntes(j)
			|| Modpack.VERSION.equals(c.modpack) && Economia.hoy() - c.diaModpack < SEMANA) {
			return false;
		}
		anotarModpack(j);
		boolean viejo = estado == Modpack.Estado.VIEJO;
		// Con una línea en blanco arriba y otra abajo, para que no se pierda entre lo demás.
		j.sendSystemMessage(Component.literal("\n").append(Texto.aviso(viejo ? "&fHay una nueva versión del modpack. " : "&fDescarga &bCalvosCraft Launcher&f o instala el modpack y tendrás voz, mapa y gestos. ")
			.append(viejo ? Texto.enlace("&a&l[Actualizar]", CalvosEnlaces.OTROS_LANZADORES) : Texto.propio("&a&l[Ver opciones]", Ventanas.MODPACK, "&7Launcher o modpack"))).append("\n"));
		return true;
	}

	/** Da por hecho el progreso del pico inicial, que si no saltaría encima de la bienvenida. */
	private static void estrenar(ServerPlayer j) {
		AdvancementHolder a = CalvosCraft.servidor().getAdvancements().get(Identifier.withDefaultNamespace("story/upgrade_tools"));
		if (a != null) {
			Logros.callar(j.getUUID(), () -> a.value().criteria().keySet().forEach(c -> j.getAdvancements().award(a, c)));
			j.getAdvancements().flushDirty(j, false);
		}
	}

	/** Quien se fue estando muerto vuelve muerto, y así no hay forma de pasar de la contraseña: se le reanima al entrar, como si hubiera reaparecido. */
	public static void reanimar(ServerPlayer j) {
		if (!j.isDeadOrDying()) {
			return;
		}
		REANIMADOS.add(j.getUUID());
		j.deathTime = 0;
		j.setHealth(j.getMaxHealth());
		j.removeAllEffects();
		j.clearFire();
		j.getFoodData().setFoodLevel(20);
		j.getFoodData().setSaturation(5);
		j.setExperienceLevels(0);
		j.setExperiencePoints(0);
		j.setPose(Pose.STANDING);
	}

	private static void recibir(ServerPlayer j) {
		Visible.identificado(j);
		if (REANIMADOS.remove(j.getUUID())) {
			alSpawn(j);
			MuertesSeguidas.renacer(j);
		}
		String nombre = j.getGameProfile().name();
		Parcelas.recordar(j.getUUID(), nombre);
		Cuentas.alEntrar(j);
		boolean nuevo = Parcelas.estrenarKit(j.getUUID());
		Economia.activo(j);
		Antiguedad.alEntrar(j.getUUID());
		Amistades.llega(j);
		Vinculos.entra(j);
		Consejos.entrar(j);
		j.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
		j.connection.send(new ClientboundSetSubtitleTextPacket(Texto.de(nuevo ? "&fBienvenido, &b" + nombre : "&fHola de nuevo, &b" + nombre)));
		j.connection.send(new ClientboundSetTitleTextPacket(Texto.titulo()));
		// Señal que entiende Xaero's Minimap: sin radar de jugadores, que con PvP sería hacer trampa.
		// La palabra del final hace que la tome por un punto compartido y no la escriba en el chat; sola, dejaba una línea en blanco.
		if (ServerPlayNetworking.getSendable(j).stream().anyMatch(canal -> canal.getNamespace().equals("xaerominimap"))) {
			j.sendSystemMessage(Component.literal("§f§a§i§r§x§a§e§r§oxaero-waypoint:"));
		}
		if (nuevo) {
			alSpawn(j);
			for (ItemStack i : new ItemStack[] {
				new ItemStack(Items.STONE_SWORD), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE),
				new ItemStack(Items.BREAD, 16), new ItemStack(Items.TORCH, 16)
			}) {
				j.getInventory().add(i);
			}
			Mercado.asentar(j);
			estrenar(j);
			Seguimiento.estrenar(j);
			for (ServerPlayer otro : CalvosCraft.servidor().getPlayerList().getPlayers()) {
				if (otro != j && Sesion.iniciada(otro)) {
					otro.sendSystemMessage(Chat.recien(j).append(Texto.de("&fDamos la bienvenida a &l" + nombre)));
				}
			}
		}
		Recorrido.entrar(j);
		LLEGADAS.put(j.getUUID(), new Llegada(CalvosCraft.servidor().getTickCount() + LOGO, nuevo, false));
		if (!nuevo) { // A quien llega por primera vez lo guía Ivy.
			Recordatorio.entrar(j);
		}
		Discord.ivy((nuevo ? "🆕 **" + nombre + "** ha entrado por primera vez" : "🟢 **" + nombre + "** ha entrado"));
	}
}
