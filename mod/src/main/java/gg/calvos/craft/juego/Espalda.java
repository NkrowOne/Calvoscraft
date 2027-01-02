package gg.calvos.craft.juego;

import com.mojang.datafixers.util.Pair;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.EntityAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.red.EspaldaPayload;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import gg.calvos.craft.red.GestoPuestoPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que cada jugador lleva a la espalda. Solo hay un sitio, así que se ve una cosa: lo que se añada aquí tiene que decidir en {@link #de} qué se enseña.
 * La guitarra va además de la mochila o de lo que se lleva en el hombro: la tiene a la espalda quien la lleva consigo sin tocarla.
 * Quien juega con el modpack lo ve pegado al cuerpo, y también el suyo (cliente/CapaEspalda.java); con Minecraft sin mods es una figura que lo acompaña,
 * y en Bedrock va como si fuera un peto, así que con uno puesto no se ve.
 */
public final class Espalda {
	private static final int CADA = 10, REPITE = 20;
	/** Lo que mide un punto del dibujo de un jugador, en bloques, y a qué altura tiene los hombros, en puntos. */
	private static final float PUNTO = 0.9375F / 16, HOMBROS = 24;
	/** Desde cuántos grados de giro del cuerpo se avisa. */
	private static final float GIRO = 3;

	static final int SIN_TINTE = 0xFFFFFF;

	/** Dónde va cada complemento, en puntos del cuerpo, desde la base del cuello: a su izquierda, hacia abajo y hacia atrás; y cuánto se gira, se ladea (en grados) y mide. */
	public record Colgado(float x, float y, float z, float vuelta, float ladea, float escala) {
	}

	/** El disfraz de dinosaurio ({@link JuguetesGrandes.Disfraz}) ocupa el mismo sitio, pero viste el cuerpo entero. En Bedrock va con las patas del que se lleva en la mano. */
	public static final String DISFRAZ = "juguete/dino";
	private static final String DISFRAZ_BEDROCK = "arma/disfraz_dino";

	/** Lo que no es una mochila (ver {@link Feria}). También lo usa cliente/CapaEspalda.java. */
	public static final Map<String, Colgado> COLGADOS = Map.of(
		"arma/guitarra", new Colgado(0, 5.5F, 3.1F, 0, -38, 0.42F), "arma/electrica", new Colgado(0, 5.5F, 3.1F, 0, -38, 0.42F), "arma/alas", new Colgado(0, 4, 2.6F, 0, 0, 0.62F),
		"arma/buho", new Colgado(5.6F, -4.6F, 0.4F, 180, 0, 0.36F), "arma/farol", new Colgado(-9, -6, 4, 180, 0, 0.4F),
		"arma/manto", new Colgado(0, 8, 2.4F, 0, 0, 0.62F), "arma/mechita", new Colgado(5.9F, -4.7F, 0.4F, 180, 0, 0.38F),
		DISFRAZ, new Colgado(0, 2.44F, 0, 180, 0, 0.98F));

	/** Lo que se lleva en el hombro y deja libre la espalda. */
	private static final Set<String> AL_HOMBRO = Set.of("buho", "farol", "mechita");
	/** Lo que abulta la mochila de cada talla, en puntos: la guitarra va detrás. */
	private static final float[] BULTO = {4.4F, 6, 6.7F};

	private static final Map<UUID, List<Puesta>> PUESTAS = new HashMap<>();
	private static final Map<UUID, List<Figura>> FIGURAS = new HashMap<>();
	/** Lo último que recibió cada uno con el modpack, y lo que ve puesto en otro cada jugador de Bedrock. */
	private static final Map<UUID, List<Puesta>> ENVIADO = new HashMap<>();
	private static final Map<UUID, Map<UUID, Puesta>> EN_BEDROCK = new HashMap<>();

	private Espalda() {
	}

	public static void registrar() {
		// Al dejar de verlo o volver a verlo, Minecraft le manda la ropa de verdad: hay que ponérselo otra vez.
		EntityTrackingEvents.START_TRACKING.register((e, quien) -> olvidar(e.getUUID(), quien));
		EntityTrackingEvents.STOP_TRACKING.register((e, quien) -> olvidar(e.getUUID(), quien));
	}

	private static void olvidar(UUID de, ServerPlayer quien) {
		Map<UUID, Puesta> ve = EN_BEDROCK.get(quien.getUUID());
		if (ve != null) {
			ve.remove(de);
		}
	}

	/** Lo que se le ve ahora. La mochila o la guitarra que lleva en la mano ya se ve ahí. */
	private static List<Puesta> de(ServerPlayer j) {
		if (!j.isAlive() || j.isSpectator() || j.isInvisible() || !Sesion.iniciada(j)) {
			return List.of();
		}
		if (JuguetesGrandes.disfrazado(j.getUUID())) {
			return List.of(new Puesta(j.getUUID(), DISFRAZ, SIN_TINTE, 0));
		}
		if (j.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
			return List.of();
		}
		// Lo que se ha elegido ver va antes que la mochila. En una partida, los complementos no se llevan.
		boolean juega = Juegos.juega(j), toca = Feria.guitarra(j.getMainHandItem()) != null || Feria.guitarra(j.getOffhandItem()) != null;
		Feria.Objeto o = juega ? null : Feria.de(Parcelas.cuenta(j.getUUID()).espalda);
		List<Puesta> l = new ArrayList<>(2);
		float detras = 0;
		if (o != null) {
			if (!toca || !Feria.GUITARRAS.contains(o.clave())) {
				l.add(new Puesta(j.getUUID(), o.modelo().substring(CalvosCraft.ID.length() + 1), SIN_TINTE, 0));
			}
		} else {
			ItemStack suya = Mochila.puesta(j);
			if (!suya.isEmpty()) {
				Mochila.Aspecto a = Mochila.aspecto(suya);
				l.add(new Puesta(j.getUUID(), a.modelo(), a.tela(), a.baja()));
				detras = BULTO[a.talla()];
			}
		}
		String guitarra = juega || toca || o != null && !AL_HOMBRO.contains(o.clave()) ? null : Feria.guitarra(j);
		if (guitarra != null) {
			l.add(new Puesta(j.getUUID(), "arma/" + guitarra, SIN_TINTE, detras));
		}
		return l;
	}

	public static void tick(MinecraftServer s) {
		FIGURAS.values().forEach(l -> l.forEach(Figura::girar));
		if (s.getTickCount() % CADA != 0) {
			return;
		}
		List<ServerPlayer> todos = s.getPlayerList().getPlayers();
		for (ServerPlayer j : todos) {
			List<Puesta> p = de(j), antes = PUESTAS.put(j.getUUID(), p);
			List<Figura> f = FIGURAS.getOrDefault(j.getUUID(), List.of());
			// Al reaparecer, el jugador es otra entidad; al cambiar de mundo, la figura se queda en el de antes.
			if (!p.equals(antes) || !f.isEmpty() && (f.getFirst().de != j || f.getFirst().mundo != j.level())) {
				f.forEach(Figura::destroy);
				FIGURAS.put(j.getUUID(), p.stream().map(q -> new Figura(j, q)).toList());
			}
			enBedrock(j, p.isEmpty() ? null : p.getFirst());
		}
		List<Puesta> puestas = todos.stream().flatMap(j -> PUESTAS.get(j.getUUID()).stream()).toList();
		for (ServerPlayer j : todos) {
			if (conCapa(j) && !puestas.equals(ENVIADO.getOrDefault(j.getUUID(), List.of()))) {
				ENVIADO.put(j.getUUID(), puestas);
				ServerPlayNetworking.send(j, new EspaldaPayload(puestas));
			}
		}
	}

	/** El disfraz que lleva puesto hace algo una vez. Lo ve quien lo dibuja con su modpack, también él. */
	static void gesto(ServerPlayer j, String gesto) {
		GestoPuestoPayload p = new GestoPuestoPayload(j.getUUID(), DISFRAZ, gesto);
		Stream.concat(Stream.of(j), PlayerLookup.tracking(j).stream().filter(q -> q != j)).filter(q -> ServerPlayNetworking.canSend(q, GestoPuestoPayload.TYPE)).forEach(q -> ServerPlayNetworking.send(q, p));
	}

	/** Si lo dibuja su modpack, pegado al cuerpo. */
	static boolean conCapa(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, EspaldaPayload.TYPE);
	}

	/** Lo que añade la ficha de lo que se lleva a la espalda para quien no se lo va a ver puesto. */
	static String aviso(ServerPlayer j) {
		return conCapa(j) || Bedrock.es(j) ? "" : " Sin el modpack no verás cómo te queda. Los demás, sí.";
	}

	public static void salir(UUID id) {
		PUESTAS.remove(id);
		ENVIADO.remove(id);
		EN_BEDROCK.remove(id);
		EN_BEDROCK.values().forEach(m -> m.remove(id));
		List<Figura> f = FIGURAS.remove(id);
		if (f != null) {
			f.forEach(Figura::destroy);
		}
	}

	private static void enBedrock(ServerPlayer j, Puesta p) {
		ItemStack peto = j.getItemBySlot(EquipmentSlot.CHEST);
		Puesta toca = peto.isEmpty() || p != null && p.modelo().equals(DISFRAZ) ? p : null;
		PlayerLookup.tracking(j).stream().filter(quien -> quien != j).forEach(quien -> vestir(j, quien, peto, toca));
		// Él también se ve con ello. No está en su inventario, así que se lo quita cualquier ventana, otro mundo o volver a nacer: se le repite.
		if (toca != null && j.tickCount % REPITE < CADA) {
			olvidar(j.getUUID(), j);
		}
		vestir(j, j, peto, toca);
	}

	private static void vestir(ServerPlayer j, ServerPlayer quien, ItemStack peto, Puesta toca) {
		if (!Bedrock.es(quien)) {
			return;
		}
		Map<UUID, Puesta> ve = EN_BEDROCK.computeIfAbsent(quien.getUUID(), x -> new HashMap<>());
		Puesta antes = toca == null ? ve.remove(j.getUUID()) : ve.put(j.getUUID(), toca);
		if (toca == null ? antes != null : !toca.equals(antes)) {
			quien.connection.send(new ClientboundSetEquipmentPacket(j.getId(), List.of(Pair.of(EquipmentSlot.CHEST, toca == null ? peto : enElPecho(toca)))));
		}
	}

	/** Cada color es un objeto distinto en Bedrock: ver herramientas/generar_bedrock.py. */
	private static ItemStack enElPecho(Puesta p) {
		if (COLGADOS.containsKey(p.modelo())) {
			return Botonera.con(new ItemStack(Items.PAPER), (p.modelo().equals(DISFRAZ) ? DISFRAZ_BEDROCK : p.modelo()).replace("arma/", "arma/puesta/"));
		}
		return Botonera.con(new ItemStack(Items.PAPER), p.modelo().replace("mochila/", "mochila/puesta/") + "_" + Mochila.nombreDe(p.color()));
	}

	private static ItemStack objeto(Puesta p) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, p.modelo()));
		if (!COLGADOS.containsKey(p.modelo())) {
			i.set(DataComponents.CUSTOM_MODEL_DATA, Mochila.tinte(p.color()));
		}
		return i;
	}

	/** Para quien juega en Java sin el modpack. No es una entidad del mundo: solo existe en las pantallas de quienes la ven. */
	private static final class Figura extends ElementHolder {
		private final ServerPlayer de;
		private final ServerLevel mundo;
		private final float baja;
		private final Colgado colgado;
		private final ItemDisplayElement pieza;
		private float giro = Float.NaN;
		private boolean agachado;

		Figura(ServerPlayer de, Puesta p) {
			this.de = de;
			this.mundo = de.level();
			this.baja = p.baja();
			this.colgado = COLGADOS.get(p.modelo());
			this.pieza = new ItemDisplayElement(objeto(p));
			this.pieza.setItemDisplayContext(this.colgado == null ? ItemDisplayContext.FIXED : ItemDisplayContext.NONE);
			this.pieza.setScale(new Vector3f(this.colgado == null ? 0.9375F : 0.9375F * this.colgado.escala));
			this.pieza.setViewRange(0.5F);
			this.pieza.setTeleportDuration(2);
			this.pieza.setInterpolationDuration(2);
			this.pieza.ignorePositionUpdates();
			this.agachado = de.isCrouching();
			this.colocar();
			this.girar();
			this.addPassengerElement(this.pieza);
			EntityAttachment.ofTicking(this, de);
			// A quien ya lo tenía a la vista le llega la figura, pero no que va subida al jugador: se quedaría bajo el suelo.
			for (ServerPlayer quien : PlayerLookup.tracking(de)) {
				if (this.getWatchingPlayers().contains(quien.connection)) {
					quien.connection.send(new ClientboundSetPassengersPacket(de));
				}
			}
		}

		/** Va sentada en lo alto de quien la lleva: desde ahí, abajo y atrás. Agachado, el cuerpo se inclina hacia delante. */
		private void colocar() {
			Colgado c = this.colgado;
			boolean entero = c != null && c == COLGADOS.get(DISFRAZ);
			float inclina = this.agachado && !entero ? 0.5F : 0, hombros = (HOMBROS - (this.agachado ? entero ? 1.5F : 3.2F : 0)) * PUNTO;
			Vector3f v = (c == null ? new Vector3f(0, -this.baja, -2.2F) : new Vector3f(c.x, -c.y, -c.z - this.baja)).mul(PUNTO).rotateX(inclina);
			this.pieza.setTranslation(v.add(0, hombros - (this.agachado ? 1.5F : 1.8F), 0));
			Quaternionf q = new Quaternionf().rotateX(inclina).rotateY(Mth.PI);
			this.pieza.setLeftRotation(c == null ? q : q.rotateY(c.vuelta * Mth.DEG_TO_RAD).rotateZ(c.ladea * Mth.DEG_TO_RAD));
		}

		void girar() {
			if (Float.isNaN(this.giro) || Math.abs(Mth.wrapDegrees(this.de.yBodyRot - this.giro)) > GIRO) {
				this.giro = this.de.yBodyRot;
				this.pieza.setYaw(this.giro);
			}
			// Nadando o volando el cuerpo va tumbado, y la figura no puede seguirlo.
			this.pieza.setViewRange(this.de.isVisuallySwimming() || this.de.isSleeping() ? 0 : 0.5F);
			if (this.agachado != this.de.isCrouching()) {
				this.agachado = !this.agachado;
				this.colocar();
				this.pieza.startInterpolation();
			}
		}

		@Override
		public boolean startWatching(ServerGamePacketListenerImpl c) {
			ServerPlayer j = c.player;
			return j != this.de && PaqueteRecursos.tiene(j) && !Bedrock.es(j) && !conCapa(j) && super.startWatching(c);
		}
	}
}
