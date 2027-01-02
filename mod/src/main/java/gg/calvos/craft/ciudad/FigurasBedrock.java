package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Pair;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Lo que en la ciudad es un modelo o un texto flotante de Java, para los de Bedrock. Geyser no traduce los modelos, y los textos los dibuja por encima de las paredes.
 * A ellos se les manda una entidad normal que {@link gg.calvos.craft.red.ExtensionGeyser} cambia por la suya del paquete de servidor/bedrock (herramientas/generar_bedrock.py).
 * Cuál se dibuja, hacia dónde mira y qué cara pone son propiedades de esa entidad, y pueden ser distintas para cada jugador.
 */
public final class FigurasBedrock {
	/** Lo pone la extensión de Geyser al arrancar; sin Geyser se queda vacío. */
	public static volatile Avisador avisador;
	/** Las lee Geyser desde sus propios hilos. */
	private static final Map<UUID, Figura> FIGURAS = new ConcurrentHashMap<>();
	private static final JsonObject DATOS = Boceto.json("bedrock.json");

	public interface Avisador {
		void avisar(UUID jugador, UUID figura, String propiedad, float valor);
	}

	/** Las esculturas mucho mayores que las demás van en otra entidad: Bedrock mide igual todas las de una, y con la medida de las pequeñas las grandes desaparecían al mirar hacia abajo. */
	public static final String[] TALLAS = {"", "_grande", "_juego", "_rotulo", "_juguete"};

	/** @param tipo el nombre de la entidad en el paquete: persona, zona_ivy, rotulo, pieza, avioneta, obra, expuesto, cielo, mueble, ruleta, tragaperras, rueda, bote, mano, plato, fichas, pizarra, marcador, cordel, aro, cartel o una de {@link Criatura#TODAS} */
	public record Figura(String tipo, Map<String, Float> valores, Map<UUID, Map<String, Float>> propios) {
		/** El de su talla. Los modelos por los que puede ir cambiando una escultura son de la misma. */
		@Override
		public String tipo() {
			return this.tipo.equals("obra") ? this.tipo + DATOS.getAsJsonArray("obras_talla").get(this.valores.getOrDefault("cual", 0F).intValue()).getAsString() : this.tipo;
		}

		public Map<String, Float> para(UUID jugador) {
			Map<String, Float> todos = new ConcurrentHashMap<>(this.valores);
			todos.putAll(this.propios.getOrDefault(jugador, Map.of()));
			return todos;
		}
	}

	private FigurasBedrock() {
	}

	public static Figura de(UUID id) {
		Figura f = FIGURAS.get(id);
		if (f == null) {
			f = MuebleBedrock.de(id);
		}
		if (f == null) {
			f = CartelBedrock.de(id);
		}
		return f != null ? f : ObraBedrock.de(id);
	}

	private static Figura nueva(UUID id, String tipo) {
		Figura f = new Figura(tipo, new ConcurrentHashMap<>(), new ConcurrentHashMap<>());
		FIGURAS.put(id, f);
		return f;
	}

	// --- Qué hay dibujado ------------------------------------------------------------------------------------

	private static int puesto(String lista, String cual) {
		JsonArray a = DATOS.getAsJsonArray(lista);
		for (int i = 0; i < a.size(); i++) {
			if (a.get(i).getAsString().equals(cual)) {
				return i;
			}
		}
		throw new IllegalArgumentException(lista + ": " + cual);
	}

	static int persona(String id) {
		return puesto("personas", id);
	}

	static boolean hayPersona(String id) {
		return DATOS.getAsJsonArray("personas").contains(new JsonPrimitive(id));
	}

	static int cara(String nombre) {
		return puesto("caras", nombre);
	}

	/** La madera de una tabla de un poste de cartel, o -1. */
	static int cartel(String madera) {
		return DATOS.getAsJsonArray("carteles").contains(new JsonPrimitive(madera)) ? puesto("carteles", madera) : -1;
	}

	static int pieza(String nombre) {
		return puesto("piezas", nombre);
	}

	static boolean hayObra(String modelo) {
		return DATOS.getAsJsonArray("obras").contains(new JsonPrimitive(modelo));
	}

	/** @param modelo el de Java: entrada/arco, monumento/calva5… */
	public static int obra(String modelo) {
		return puesto("obras", modelo);
	}

	/** Dónde está la figura con todas las luces de la pista: se mueve sola, en el aparato de cada uno. */
	static JsonArray haces() {
		return DATOS.getAsJsonArray("haces");
	}

	/** Lo que se puede exponer en una parcela, o -1 si no está dibujado. */
	public static int expuesto(String modelo) {
		return DATOS.getAsJsonArray("expuestos").asList().indexOf(new JsonPrimitive(modelo));
	}

	/** El mismo dibujo en otro fotograma de su animación, o el de siempre si no está animado. */
	static int obra(String modelo, int fotograma) {
		return fotograma > 0 && DATOS.getAsJsonArray("obras").contains(new JsonPrimitive(modelo + "@" + fotograma)) ? obra(modelo + "@" + fotograma) : obra(modelo);
	}

	/** @param barrio el del poste para ir de un barrio a otro */
	static int cielo(String barrio) {
		return puesto("cielos", barrio);
	}

	/** La tarjeta de ese premio en la hoja de la Calvomática. */
	public static int tarjeta(String premio) {
		return puesto("tarjetas", premio);
	}

	/** El rótulo dibujado con ese texto, o 0 si no lo hay: entonces se ve como texto flotante. */
	static int rotulo(String clave) {
		JsonElement e = DATOS.getAsJsonObject("rotulos").get(clave);
		return e == null ? 0 : e.getAsInt();
	}

	/** @param texto con los colores de {@link gg.calvos.craft.juego.Texto}, que aquí no cuentan */
	static int rotulo(String texto, float tamano) {
		return rotulo(texto.replaceAll("&[0-9a-fl]", "") + "|" + new BigDecimal(Float.toString(tamano)).stripTrailingZeros().toPlainString());
	}

	/** Un {@link Globo} dibujado: los nombres y los avisos que siempre dicen lo mismo. */
	static int globo(String texto, float tamano) {
		return rotulo("globo|" + texto, tamano);
	}

	// --- Las propiedades ---------------------------------------------------------------------------------------

	private static void avisar(UUID j, UUID figura, String propiedad, float valor) {
		Avisador a = avisador;
		if (a != null) {
			a.avisar(j, figura, propiedad, valor);
		}
	}

	/** Para todos. */
	private static void valor(ServerLevel nivel, UUID id, String propiedad, float valor) {
		Figura f = FIGURAS.get(id);
		if (f == null) {
			return; // Se ha descargado su zona: quien la usa la vuelve a crear en un segundo.
		}
		Float antes = f.valores.put(propiedad, valor);
		if ((antes == null ? 0F : antes) != valor) {
			for (ServerPlayer j : nivel.players()) {
				if (Adorno.esBedrock(j)) {
					avisar(j.getUUID(), id, propiedad, valor);
				}
			}
		}
	}

	/** Solo para ese jugador. */
	private static void valor(UUID j, UUID id, String propiedad, float valor) {
		Figura f = FIGURAS.get(id);
		if (f == null) {
			return;
		}
		Float antes = f.propios.computeIfAbsent(j, k -> new ConcurrentHashMap<>()).put(propiedad, valor);
		if ((antes == null ? f.valores.getOrDefault(propiedad, 0F) : antes) != valor) {
			avisar(j, id, propiedad, valor);
		}
	}

	// --- Las entidades -----------------------------------------------------------------------------------------

	/** Algo que está quieto. Es un cristal del End, que es de lo poco que Geyser traduce sin añadirle nada suyo. */
	public static final class Ancla extends EndCrystal {
		private final Predicate<ServerPlayer> ve;

		public Ancla(ServerLevel nivel, String tipo) {
			this(nivel, tipo, j -> true);
		}

		/** @param ve qué jugadores de Bedrock */
		public Ancla(ServerLevel nivel, String tipo, Predicate<ServerPlayer> ve) {
			super(EntityTypes.END_CRYSTAL, nivel);
			this.ve = ve;
			this.setShowBottom(false);
			this.setPermanentlyInvulnerable(true);
			this.setNoGravity(true);
			this.blocksBuilding = false; // Un cristal ocupa dos bloques: a su lado nadie podría construir.
			nueva(this.getUUID(), tipo);
		}

		public Ancla con(String propiedad, float valor) {
			valor((ServerLevel) this.level(), this.getUUID(), propiedad, valor);
			return this;
		}

		void para(ServerPlayer j, String propiedad, float valor) {
			valor(j.getUUID(), this.getUUID(), propiedad, valor);
		}

		public Ancla poner(double x, double y, double z) {
			this.setPos(x, y, z);
			Vida.pasajera((ServerLevel) this.level(), this);
			return this;
		}

		/** De los cristales, el juego no manda la posición si no se le pide. */
		public void mover(double x, double y, double z) {
			this.setPos(x, y, z);
			this.needsSync = true;
		}

		@Override
		public void tick() {
		}

		/** Si alguien pudiera golpearlo, explotaría. */
		@Override
		public boolean isAttackable() {
			return false;
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return Adorno.esBedrock(j) && this.ve.test(j) && super.broadcastToPlayer(j);
		}

		@Override
		public void onRemoval(RemovalReason por) {
			super.onRemoval(por);
			FIGURAS.remove(this.getUUID());
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** Ivy o un vecino. Es un vendedor ambulante que no hace nada: mide lo mismo que un jugador y en el móvil sale el botón para hablarle. */
	static class Persona extends WanderingTrader {
		private double aX;
		private double aZ;
		private int faltan;
		private Predicate<ServerPlayer> ve = j -> true;

		Persona(ServerLevel nivel, String quien, String etiqueta) {
			this(nivel, "persona");
			this.addTag(etiqueta);
			this.con("cual", persona(quien));
		}

		/** @param ve qué jugadores de Bedrock */
		Persona(ServerLevel nivel, String quien, String etiqueta, Predicate<ServerPlayer> ve) {
			this(nivel, quien, etiqueta);
			this.ve = ve;
		}

		/** Otra figura del paquete a la que se puede tocar. */
		Persona(ServerLevel nivel, String tipo) {
			super(EntityTypes.WANDERING_TRADER, nivel);
			this.setNoAi(true);
			this.setSilent(true);
			this.setPermanentlyInvulnerable(true);
			this.setNoGravity(true);
			this.setPersistenceRequired();
			nueva(this.getUUID(), tipo);
		}

		Persona con(String propiedad, float valor) {
			valor((ServerLevel) this.level(), this.getUUID(), propiedad, valor);
			return this;
		}

		void para(ServerPlayer j, String propiedad, float valor) {
			valor(j.getUUID(), this.getUUID(), propiedad, valor);
		}

		/** Aunque ya no esté en el servidor. */
		void para(UUID j, String propiedad, float valor) {
			valor(j, this.getUUID(), propiedad, valor);
		}

		void mirar(float cuerpo, float cabeza, float altura) {
			this.setYRot(cuerpo);
			this.setYBodyRot(cuerpo);
			this.setYHeadRot(cabeza);
			this.setXRot(altura);
		}

		/** Lo que lleva en la mano, también si ya la están viendo: su tic no hace nada, así que no lo avisa ella. */
		void coger(ItemStack cosa) {
			this.setItemSlot(EquipmentSlot.MAINHAND, cosa);
			((ServerLevel) this.level()).getChunkSource().sendToTrackingPlayers(this, new ClientboundSetEquipmentPacket(this.getId(), List.of(Pair.of(EquipmentSlot.MAINHAND, cosa))));
		}

		/** Llega a ese punto en esos tics, sin tirones. */
		void ir(double x, double z, int tics) {
			this.aX = x;
			this.aZ = z;
			this.faltan = tics;
		}

		/** Cada dos tics. */
		void andar() {
			if (this.faltan > 0) {
				double parte = Math.min(1, 2.0 / this.faltan);
				this.setPos(this.getX() + (this.aX - this.getX()) * parte, this.getY(), this.getZ() + (this.aZ - this.getZ()) * parte);
				this.faltan -= 2;
			}
		}

		@Override
		public void tick() {
		}

		@Override
		public InteractionResult mobInteract(Player j, InteractionHand mano) {
			return InteractionResult.CONSUME;
		}

		@Override
		public boolean hurtServer(ServerLevel nivel, DamageSource por, float cuanto) {
			return false;
		}

		@Override
		public boolean isPushable() {
			return false;
		}

		@Override
		public boolean canBeLeashed() {
			return false;
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return Adorno.esBedrock(j) && this.ve.test(j) && super.broadcastToPlayer(j);
		}

		@Override
		public void onRemoval(RemovalReason por) {
			super.onRemoval(por);
			FIGURAS.remove(this.getUUID());
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** La figura de una criatura del juego: la sigue, y los golpes que recibe son para ella. */
	static final class Doble extends Persona {
		private final LivingEntity de;

		Doble(ServerLevel nivel, String tipo, LivingEntity de) {
			super(nivel, tipo);
			this.de = de;
		}

		@Override
		public boolean hurtServer(ServerLevel nivel, DamageSource por, float cuanto) {
			return this.de.hurtServer(nivel, por, cuanto);
		}

		@Override
		public InteractionResult mobInteract(Player j, InteractionHand mano) {
			return InteractionResult.PASS;
		}
	}
}
