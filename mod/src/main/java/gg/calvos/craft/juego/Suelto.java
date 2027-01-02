package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Maqueta;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Un juguete del bazar fuera de la mano de su dueño. La regla es una sola para todos y está aquí: el objeto no sale nunca del inventario, lo que vuela o se coloca es una copia,
 * y cada jugador tiene una como mucho. Se recoge sola si él se aleja más de {@link #LEJOS} bloques, a los {@link #DURA} tics, si deja de llevar el objeto encima, si muere,
 * se desconecta, cambia de mundo, entra en un juego, en combate o en modo creativo, o si el servidor se detiene; y también con otro clic. Así no se pierde ni se duplica.
 * Lo que hace cada uno está en {@link JuguetesDeMano}, en {@link JuguetesGrandes} y en {@link Pollo}.
 */
public abstract class Suelto {
	static final int LEJOS = 32, DURA = 10 * 60 * 20;
	/** Lo que duran, en tics, los sonidos que se repiten. Los hace herramientas/generar_sonidos_juguetes.py, que lee de aquí estas cifras. */
	private static final Map<String, Integer> VUELTAS = Map.of("tiovivo", 480, "disco", 320, "platillo", 80);
	/** Hasta dónde se oyen, y lo cerca que pueden estar dos con música. */
	private static final int OYEN = 32, SIN_JUNTAR = 24;
	/** Las zonas a las que se puede hacer clic. */
	public static final String ETIQUETA = "calvoscraft_suelto";
	/** Lo que se añade al modelo del objeto mientras el juguete está fuera. */
	static final String FUERA_DE_LA_MANO = "_1";

	private static final Map<UUID, Suelto> FUERA = new LinkedHashMap<>();
	private static final Map<UUID, Clic> ULTIMO = new HashMap<>();

	private record Clic(Feria.Objeto con, int cuando) {
	}

	protected final ServerPlayer j;
	protected final ServerLevel nivel;
	protected final Feria.Objeto objeto;
	protected final List<Maqueta> piezas = new ArrayList<>();
	/** Tics desde que salió. */
	protected int t;
	/** Quién está oyendo su música, y desde qué tic. */
	private final Map<UUID, Integer> oyentes = new HashMap<>();

	protected Suelto(ServerPlayer j, Feria.Objeto objeto) {
		this.j = j;
		this.nivel = (ServerLevel) j.level();
		this.objeto = objeto;
	}

	// --- Lo que decide cada juguete --------------------------------------------------------------------------------------

	/** Lo saca. @return por qué no puede salir aquí, o null si ya ha salido */
	protected abstract String empezar();

	/** Cada tic. @return si sigue fuera */
	protected abstract boolean seguir();

	/** Dónde está, para saber si su dueño se ha alejado. */
	protected abstract Vec3 donde();

	/** Si algo suyo se ha quitado solo, porque se ha descargado su zona. */
	protected boolean perdido() {
		return this.piezas.stream().anyMatch(Maqueta::perdida);
	}

	/** Otro clic con el mismo juguete. @return si ha hecho algo; si no, se recoge */
	protected boolean clic() {
		return false;
	}

	/** Alguien ha hecho clic en una de sus zonas. */
	protected void tocar(ServerPlayer quien, Entity zona, boolean golpe) {
	}

	/** Antes de quitar sus piezas. */
	protected void alTerminar() {
	}

	/** Si lo sigue teniendo. Los que se sujetan piden que esté en la mano. */
	protected boolean lleva() {
		return Feria.es(this.objeto).test(this.j.containerMenu.getCarried()) || this.j.getInventory().contains(Feria.es(this.objeto));
	}

	protected final boolean enMano() {
		return Feria.es(this.objeto).test(this.j.getMainHandItem()) || Feria.es(this.objeto).test(this.j.getOffhandItem());
	}

	/** Si ahora en la mano no se ve, o se ve otra cosa: el carrete, la caja abierta o la palanca bajada (herramientas/generar_juguetes.py). En el inventario se ve siempre igual. */
	protected boolean otroEnMano() {
		return true;
	}

	/** Si tiene música: entonces no puede haber otro igual de ruidoso al lado. */
	protected boolean musical() {
		return false;
	}

	// --- La regla ----------------------------------------------------------------------------------------------------------

	static Suelto de(UUID id) {
		return FUERA.get(id);
	}

	static void usar(ServerPlayer j, Feria.Objeto o) {
		// Con el botón apretado, el clic se repite en cuanto acaba la espera: si contara, el juguete no pararía de entrar y salir.
		int ahora = CalvosCraft.servidor().getTickCount();
		Clic ultimo = ULTIMO.put(j.getUUID(), new Clic(o, ahora));
		if (ultimo != null && ultimo.con == o && ahora - ultimo.cuando <= o.espera() + 6) {
			return;
		}
		Suelto antes = FUERA.get(j.getUUID());
		if (antes != null && antes.objeto == o) {
			if (!antes.clic()) {
				antes.recoger("&fHas recogido: &e" + o.nombre());
			}
			return;
		}
		if (Combate.enCombate(j) || Obra.activa(j)) {
			j.sendSystemMessage(Texto.de(Obra.activa(j) ? "&cNo puedes usarlo en modo creativo" : "&cEstás en combate: no puedes usarlo"), true);
			return;
		}
		Suelto s = nuevo(j, o);
		String pega = s.musical() && FUERA.values().stream().anyMatch(q -> q != antes && q.musical() && q.nivel == s.nivel && q.donde().distanceTo(j.position()) < SIN_JUNTAR) ? "Ya hay otro juguete con música cerca" : s.empezar();
		if (pega != null) {
			s.piezas.forEach(Maqueta::quitar);
			j.sendSystemMessage(Texto.de("&c" + pega), true);
			return;
		}
		if (antes != null) {
			antes.fin();
		}
		FUERA.put(j.getUUID(), s);
		vestir(j);
	}

	/** Pone en sus manos el modelo que toca. También arregla el que se quedó a medias en el baúl o al caerse el servidor. */
	private static void vestir(ServerPlayer j) {
		Suelto s = FUERA.get(j.getUUID());
		for (InteractionHand mano : InteractionHand.values()) {
			ItemStack i = j.getItemInHand(mano);
			Feria.Objeto o = Feria.es(i) ? Feria.de(i) : null;
			if (o != null && o.suelto()) {
				vestir(i, o, s != null && s.objeto == o && s.otroEnMano() ? FUERA_DE_LA_MANO : o.clave().equals(Pollo.CLAVE) ? Pollo.figura(j) : "");
			}
		}
	}

	/** @param figura lo que se añade al modelo: nada, si es el de siempre */
	static void vestir(ItemStack i, Feria.Objeto o, String figura) {
		Identifier toca = Identifier.parse(o.modelo() + figura);
		if (!toca.equals(i.get(DataComponents.ITEM_MODEL))) {
			i.set(DataComponents.ITEM_MODEL, toca);
		}
	}

	private static Suelto nuevo(ServerPlayer j, Feria.Objeto o) {
		return switch (o.clave()) {
			case "avion" -> new JuguetesDeMano.Avion(j, o);
			case "cojin" -> new JuguetesDeMano.Cojin(j, o);
			case "balon" -> new JuguetesDeMano.Balon(j, o);
			case "caja_sorpresa" -> new JuguetesDeMano.Caja(j, o);
			case "tarta_nata" -> new JuguetesDeMano.Tarta(j, o);
			case "cometa_tiburon" -> new JuguetesDeMano.Cometa(j, o);
			case "platillo" -> new JuguetesGrandes.Platillo(j, o);
			case "bola_disco" -> new JuguetesGrandes.Disco(j, o);
			case "dragon_papel" -> new JuguetesGrandes.Dragon(j, o);
			case "disfraz_dino" -> new JuguetesGrandes.Disfraz(j, o);
			case "tiovivo" -> new JuguetesGrandes.Tiovivo(j, o);
			case "detonador" -> new JuguetesGrandes.Detonador(j, o);
			case Pollo.CLAVE -> new Pollo.Lanzado(j, o);
			default -> throw new IllegalArgumentException(o.clave());
		};
	}

	/** @return por qué hay que recogerlo ahora: null si puede seguir, o vacío si no hace falta decirlo */
	private String motivo() {
		if (this.j.hasDisconnected() || this.j.isRemoved() || !this.j.isAlive() || this.j.isSpectator() || this.j.level() != this.nivel || !Sesion.iniciada(this.j) || Obra.activa(this.j) || Juegos.juega(this.j)) {
			return "";
		}
		String vuelve = "&e" + this.objeto.nombre() + " &7· &fha vuelto a tu inventario";
		if (this.donde().distanceToSqr(this.j.position()) > LEJOS * LEJOS) {
			return vuelve + ": estabas demasiado lejos";
		}
		if (this.t % 5 == 0 && !this.lleva()) {
			return this.j.getInventory().contains(Feria.es(this.objeto)) ? vuelve : "&fHas recogido: &e" + this.objeto.nombre(); // Lo ha guardado en otra parte.
		}
		return this.t >= DURA || Combate.enCombate(this.j) || this.perdido() ? vuelve : null;
	}

	/** Lo recoge y lo dice. */
	protected final void recoger(String dicho) {
		this.fin();
		if (!dicho.isEmpty()) {
			this.j.sendSystemMessage(Texto.de(dicho), true);
			this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1);
		}
	}

	private void fin() {
		if (!FUERA.remove(this.j.getUUID(), this)) {
			return;
		}
		this.alTerminar();
		this.piezas.forEach(Maqueta::quitar);
		this.piezas.clear();
		for (UUID id : this.oyentes.keySet()) {
			this.callar(this.nivel.getServer().getPlayerList().getPlayer(id));
		}
		this.oyentes.clear();
		for (ItemStack i : this.j.getInventory()) {
			if (Feria.es(this.objeto).test(i)) {
				vestir(i, this.objeto, "");
			}
		}
	}

	static void tick(MinecraftServer s) {
		for (Suelto x : List.copyOf(FUERA.values())) {
			String por = x.motivo();
			if (por != null) {
				x.recoger(por);
				continue;
			}
			x.t++;
			if (!x.seguir()) {
				x.fin();
			} else if (x.t % 5 == 0) {
				vestir(x.j);
			}
		}
		if (s.getTickCount() % 10 == 0) {
			s.getPlayerList().getPlayers().forEach(Suelto::vestir);
		}
		JuguetesDeMano.tickCaras();
	}

	static void salir(UUID id) {
		ULTIMO.remove(id);
		Suelto s = FUERA.get(id);
		if (s != null) {
			s.fin();
		}
	}

	/** Al detenerse el servidor: quien va montado en uno se guarda ya de pie. */
	public static void terminarTodos() {
		List.copyOf(FUERA.values()).forEach(Suelto::fin);
	}

	/** Un clic en la zona de un juguete, sea de quien sea. */
	static void clicEn(ServerPlayer quien, Entity zona, boolean golpe) {
		if (!Sesion.iniciada(quien) || quien.isSpectator() || Juegos.juega(quien) || Combate.enCombate(quien)) {
			return;
		}
		for (Suelto s : List.copyOf(FUERA.values())) {
			if (s.zonas().contains(zona)) {
				s.tocar(quien, zona, golpe);
				return;
			}
		}
	}

	protected List<Entity> zonas() {
		return List.of();
	}

	// --- Sitios --------------------------------------------------------------------------------------------------------------

	/** Junto a la mano con la que se sujeta. */
	protected final Vec3 mano() {
		return this.j.getEyePosition().add(delante(this.j.getYRot()).scale(0.65)).add(delante(this.j.getYRot() + 90).scale(0.3)).add(0, -0.4, 0);
	}

	protected static Vec3 delante(float rumbo) {
		return Vec3.directionFromRotation(0, rumbo);
	}

	protected static float rumbo(Vec3 v) {
		return (float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG);
	}

	protected static float cabeceo(Vec3 v) {
		return (float) (-Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG);
	}

	protected final BlockHitResult choca(Vec3 a, Vec3 b) {
		return this.nivel.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.j));
	}

	/** El suelo al que mira, o el que tiene delante. @return null si no hay */
	protected final Vec3 suelo(double alcance) {
		Vec3 ojos = this.j.getEyePosition(), fin = ojos.add(this.j.getLookAngle().scale(alcance));
		BlockHitResult h = this.choca(ojos, fin);
		Vec3 p = h.getType() == HitResult.Type.MISS ? fin : h.getLocation().add(Vec3.atLowerCornerOf(h.getDirection().getUnitVec3i()).scale(0.3));
		BlockHitResult s = this.choca(p.add(0, 0.05, 0), p.add(0, -5, 0));
		return s.getType() == HitResult.Type.MISS || s.isInside() ? null : s.getLocation();
	}

	/** Si cabe sin tocar bloques ni tapar a un vecino o un mostrador. */
	protected final boolean cabe(Vec3 suelo, double radio, double alto) {
		AABB caja = new AABB(suelo.x - radio, suelo.y + 0.55, suelo.z - radio, suelo.x + radio, suelo.y + alto, suelo.z + radio);
		// Solo cuenta lo que hay a ras de suelo: por encima flotan adornos de la ciudad.
		AABB cerca = new AABB(caja.minX - 1, suelo.y, caja.minZ - 1, caja.maxX + 1, suelo.y + 2.2, caja.maxZ + 1);
		return this.nivel.noCollision(caja) && this.nivel.getEntities((Entity) null, cerca, e -> e.isPickable() && !(e instanceof Player)).isEmpty();
	}

	protected final double techo(Vec3 desde, double hasta) {
		return this.choca(desde, desde.add(0, hasta, 0)).getLocation().y - desde.y;
	}

	/** En la parcela de otro no se colocan cosas grandes. */
	protected final boolean ajeno(Vec3 p) {
		int zona = this.nivel.dimension() == Level.OVERWORLD ? Plano.zona(Mth.floor(p.x), Mth.floor(p.z)) : 0;
		return zona > 0 && !Parcelas.puede(zona, this.j.getUUID());
	}

	// --- Sonidos ---------------------------------------------------------------------------------------------------------------

	private static Identifier clave(String cual) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "juguete." + cual);
	}

	private static boolean oye(ServerPlayer q) {
		return PaqueteRecursos.tiene(q) || Bedrock.es(q);
	}

	/** Uno de los propios. Quien juega sin los gráficos del servidor oye en su lugar el de Minecraft que más se le parece. */
	static void sonar(ServerLevel nivel, Vec3 p, String cual, float volumen, float tono, SoundEvent parecido, float suTono) {
		Holder<SoundEvent> nuestro = Holder.direct(SoundEvent.createVariableRangeEvent(clave(cual))), otro = Holder.direct(parecido);
		long semilla = nivel.getRandom().nextLong();
		for (ServerPlayer q : nivel.players()) {
			if (q.distanceToSqr(p) < OYEN * OYEN) {
				q.connection.send(new ClientboundSoundPacket(oye(q) ? nuestro : otro, SoundSource.RECORDS, p.x, p.y, p.z, volumen, oye(q) ? tono : suTono, semilla));
			}
		}
	}

	/** Cada tic: quien se acerca la oye desde el principio, y a cada uno se le repite al acabar. Sale de esa pieza y va con ella. */
	protected final void musica(String cual, Maqueta de, float volumen) {
		if (this.t % 5 != 1) {
			return;
		}
		int dura = VUELTAS.get(cual), ahora = this.nivel.getServer().getTickCount();
		Holder<SoundEvent> suena = Holder.direct(SoundEvent.createVariableRangeEvent(clave(cual)));
		for (ServerPlayer q : this.nivel.players()) {
			boolean cerca = q.position().distanceToSqr(this.donde()) < OYEN * OYEN && !Juegos.juega(q);
			Integer desde = this.oyentes.get(q.getUUID());
			if (!cerca && desde != null) {
				this.oyentes.remove(q.getUUID());
				this.callar(q);
			} else if (cerca && oye(q) && (desde == null || ahora - desde >= dura)) {
				this.oyentes.put(q.getUUID(), ahora);
				q.connection.send(new ClientboundSoundEntityPacket(suena, SoundSource.RECORDS, de.para(q), volumen, 1, 0));
			}
		}
	}

	private void callar(ServerPlayer q) {
		if (q != null) {
			for (String cual : VUELTAS.keySet()) {
				if (cual.equals(this.objeto.clave()) || this.objeto.clave().endsWith(cual)) {
					q.connection.send(new ClientboundStopSoundPacket(clave(cual), SoundSource.RECORDS));
				}
			}
		}
	}

	/** Uno suelto que ya no hace falta oír entero. */
	protected final void cortar(String cual) {
		this.nivel.players().forEach(q -> q.connection.send(new ClientboundStopSoundPacket(clave(cual), SoundSource.RECORDS)));
	}

	/** Sobre la barra de objetos. */
	protected static void decir(ServerPlayer q, String texto) {
		q.sendSystemMessage(Texto.de(texto), true);
	}
}
