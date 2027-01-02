package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Ivy;
import gg.calvos.craft.ciudad.Maqueta;
import gg.calvos.craft.ciudad.Vida;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;

/**
 * El pollo de goma de Gus. Al pegar con él da un chillido corto y se dobla; apretándolo, uno largo que dura lo que se tarde en soltarlo o en vaciarlo; agachado, se lanza y va chillando en cada bote.
 * No hace daño ni empuja a nadie. Las grabaciones las prepara herramientas/generar_sonidos_pollo.py, y las figuras, herramientas/generar_juguetes.py.
 */
public final class Pollo {
	static final String CLAVE = "pollo_goma";
	/** Los tics que aguanta chillando: la misma cifra que AIRE en generar_sonidos_pollo.py y que en la ficha del objeto. */
	private static final int AIRE = 90;
	/** Lo que dura el apretón de quien no puede decir cuándo lo suelta: el de Bedrock. */
	private static final int SOLO = 50;
	/** Cuántas tomas hay de cada chillido, para que no se repitan. */
	private static final int CORTOS = 10, LARGOS = 5, SUELTAS = 4, AIRES = 3, BOTES = 4;
	/** Lo menos que pasa de un golpe a otro, y lo que tarda en enderezarse. */
	private static final int ENTRE = 5, SE_ENDEREZA = 8;
	/** Hasta dónde contestan los demás, y cada cuánto lo hace cada uno. */
	private static final int CORO = 12, DESCANSA = 40;
	private static final int OYEN = 32;
	/** Más agudo cuanto más arriba se mira. El largo cambia menos: con el tono cambia también lo que dura. */
	private static final float[] CORTO = {0.75F, 0.84F, 1, 1.12F, 1.26F}, LARGO = {0.88F, 0.94F, 1, 1.07F, 1.14F};
	private static final String NORMAL = "", APRETADO = "_3", DOBLADO = "_4", DE_VUELTA = "_5";
	private static final Identifier PRIMERO = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "pollo");

	private static final Map<UUID, Apreton> APRIETAN = new HashMap<>();
	private static final Map<UUID, Golpe> GOLPES = new HashMap<>();
	private static final Map<UUID, Blanco> BLANCOS = new HashMap<>();
	/** A quién le toca contestar, y cuándo. Después guarda hasta cuándo descansa. */
	private static final Map<UUID, Integer> CONTESTAN = new HashMap<>(), DESCANSAN = new HashMap<>();
	/** De cada clase de chillido, la última toma que le ha sonado a cada uno. */
	private static final Map<String, Integer> TOMAS = new HashMap<>();

	private static final class Apreton {
		final int desde, toma;
		final float tono;
		/** Se suelta solo: no se sabe cuándo lo hace el jugador. */
		final boolean solo;
		boolean vacio;

		Apreton(int desde, int toma, float tono, boolean solo) {
			this.desde = desde;
			this.toma = toma;
			this.tono = tono;
			this.solo = solo;
		}
	}

	/** @param figura la que se ve al principio: doblado por el golpe, o apretado si es él quien contesta */
	private record Golpe(int desde, String figura) {
	}

	private record Blanco(Entity quien, int cuando) {
	}

	private Pollo() {
	}

	static void registrar() {
		// Antes que nadie: un pollazo no hace daño, ni cuenta como pelea.
		AttackEntityCallback.EVENT.addPhaseOrdering(PRIMERO, Event.DEFAULT_PHASE);
		AttackEntityCallback.EVENT.register(PRIMERO, (j, nivel, mano, e, golpe) -> {
			if (!(j instanceof ServerPlayer sp) || !es(sp.getMainHandItem()) || !puede(sp)) {
				return InteractionResult.PASS;
			}
			BLANCOS.put(sp.getUUID(), new Blanco(e, ahora()));
			return e instanceof LivingEntity && !atiende(e) ? InteractionResult.FAIL : InteractionResult.PASS;
		});
	}

	/** Los de la ciudad ya tienen su manera de contestar a un golpe. */
	private static boolean atiende(Entity e) {
		return e.entityTags().contains(Vida.VECINO) || e.entityTags().contains(Ivy.ETIQUETA) || e.entityTags().contains(Vida.ETIQUETA) && !Vida.sePelea(e);
	}

	private static boolean es(ItemStack i) {
		Feria.Objeto o = Feria.de(i);
		return o != null && o.clave().equals(CLAVE);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	/** Si lo lleva en la mano, es suyo y no lo ha lanzado. */
	private static boolean puede(ServerPlayer j) {
		return Feria.enMano(j, CLAVE) && j.isAlive() && Sesion.iniciada(j) && !fuera(j);
	}

	private static boolean fuera(ServerPlayer j) {
		Suelto s = Suelto.de(j.getUUID());
		return s != null && s.objeto.clave().equals(CLAVE);
	}

	/** Aquí se engancha la reacción de quien esté cerca. */
	private static void alSonar(ServerPlayer j) {
	}

	// --- Pegar -----------------------------------------------------------------------------------------------------------

	/** El clic izquierdo, a lo que sea o al aire. */
	public static void clic(ServerPlayer j) {
		Blanco b = BLANCOS.remove(j.getUUID());
		if (!es(j.getMainHandItem()) || !puede(j) || APRIETAN.containsKey(j.getUUID())) {
			return;
		}
		Golpe antes = GOLPES.get(j.getUUID());
		if (antes != null && ahora() - antes.desde < ENTRE) {
			return;
		}
		Entity dado = b != null && ahora() - b.cuando <= 1 && !b.quien.isRemoved() ? b.quien : null;
		GOLPES.put(j.getUUID(), new Golpe(ahora(), DOBLADO));
		corto(j, 1);
		if (dado != null) {
			Vec3 p = dado.getBoundingBox().getCenter().add(0, dado.getBbHeight() * 0.25, 0);
			p = p.add(j.getEyePosition().subtract(p).normalize().scale(dado.getBbWidth() * 0.6));
			plumas(j.level(), p, 7);
			j.level().playSound(null, p.x, p.y, p.z, SoundEvents.SLIME_BLOCK_HIT, SoundSource.RECORDS, 0.6F, 1.5F);
			if (dado instanceof ServerPlayer q) {
				Suelto.decir(j, "&ePollazo a &f" + q.getScoreboardName());
				Suelto.decir(q, "&f" + j.getScoreboardName() + " &ete ha dado un pollazo");
			}
		}
		alSonar(j);
		vestir(j);
	}

	private static void corto(ServerPlayer j, float volumen) {
		Suelto.sonar(j.level(), pico(j), toma(j, "pollo_", CORTOS), volumen * Prueba.volumen(j), CORTO[Feria.altura(j, CORTO.length)] * (0.98F + j.getRandom().nextFloat() * 0.04F), SoundEvents.PARROT_IMITATE_GHAST, 1.9F);
	}

	/** Una toma distinta de la anterior. */
	private static String toma(ServerPlayer j, String cual, int cuantas) {
		return cual + TOMAS.merge(cual + j.getUUID(), j.getRandom().nextInt(cuantas), (antes, nada) -> (antes + 1 + j.getRandom().nextInt(cuantas - 1)) % cuantas);
	}

	private static Vec3 pico(ServerPlayer j) {
		return j.getEyePosition().add(j.getLookAngle().scale(0.8)).add(0, -0.2, 0);
	}

	private static void plumas(ServerLevel nivel, Vec3 p, int cuantas) {
		nivel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.FEATHER), p.x, p.y, p.z, cuantas, 0.15, 0.15, 0.15, 0.09);
	}

	// --- Apretarlo -------------------------------------------------------------------------------------------------------

	/** El clic derecho. */
	static void usar(ServerPlayer j, Feria.Objeto o) {
		if (fuera(j) || j.isShiftKeyDown()) {
			soltar(j);
			Suelto.usar(j, o);
			return;
		}
		if (APRIETAN.containsKey(j.getUUID())) {
			soltar(j); // En Bedrock, el segundo toque lo suelta.
			return;
		}
		apretar(j, Bedrock.es(j) || !j.getItemInHand(Feria.manoCon(j, CLAVE)).has(DataComponents.CONSUMABLE));
	}

	private static void apretar(ServerPlayer j, boolean solo) {
		GOLPES.remove(j.getUUID());
		CONTESTAN.remove(j.getUUID());
		// Si dos lo aprietan a la vez, que no sea la misma toma: al soltar uno, se callaría también la del otro.
		int toma = TOMAS.merge("largo" + j.getUUID(), j.getRandom().nextInt(LARGOS), (antes, nada) -> antes + 1) % LARGOS;
		for (int k = 0; k < LARGOS && ocupada(toma); k++) {
			toma = (toma + 1) % LARGOS;
		}
		Apreton a = new Apreton(ahora(), toma, LARGO[Feria.altura(j, LARGO.length)], solo);
		APRIETAN.put(j.getUUID(), a);
		Holder<SoundEvent> nuestro = Holder.direct(SoundEvent.createVariableRangeEvent(clave("largo_" + toma))), otro = Holder.direct(SoundEvents.PARROT_IMITATE_GHAST);
		for (ServerPlayer q : j.level().players()) {
			if (q.distanceToSqr(j) < OYEN * OYEN) {
				boolean oye = PaqueteRecursos.tiene(q) || Bedrock.es(q);
				q.connection.send(new ClientboundSoundEntityPacket(oye ? nuestro : otro, SoundSource.RECORDS, j, Prueba.volumen(j), oye ? a.tono : a.tono * 1.3F, j.getRandom().nextLong()));
			}
		}
		for (ServerPlayer q : j.level().players()) {
			if (q != j && q.distanceToSqr(j) < CORO * CORO && puede(q) && !APRIETAN.containsKey(q.getUUID()) && DESCANSAN.getOrDefault(q.getUUID(), 0) <= ahora()) {
				CONTESTAN.putIfAbsent(q.getUUID(), ahora() + 12 + j.getRandom().nextInt(14));
			}
		}
		vestir(j);
	}

	private static boolean ocupada(int toma) {
		return APRIETAN.values().stream().anyMatch(a -> a.toma == toma && !a.vacio);
	}

	private static void soltar(ServerPlayer j) {
		Apreton a = APRIETAN.remove(j.getUUID());
		if (a == null) {
			return;
		}
		if (a.vacio) {
			// Ya no le quedaba aire: lo coge otra vez.
			Suelto.sonar(j.level(), pico(j), toma(j, "pollo_aire_", AIRES), 0.8F * Prueba.volumen(j), a.tono, SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.6F);
		} else {
			for (ServerPlayer q : j.level().players()) {
				q.connection.send(new ClientboundStopSoundPacket(clave("largo_" + a.toma), SoundSource.RECORDS));
			}
			Suelto.sonar(j.level(), pico(j), toma(j, "pollo_suelta_", SUELTAS), Prueba.volumen(j), a.tono, SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.3F);
		}
		vestir(j);
	}

	private static Identifier clave(String cual) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "juguete.pollo_" + cual);
	}

	// --- Cómo se ve en la mano -------------------------------------------------------------------------------------------

	/** Lo que se añade al modelo del objeto. Apretado, en Java lo dibuja solo su ficha, que sabe cuánto lleva. */
	static String figura(ServerPlayer j) {
		Apreton a = APRIETAN.get(j.getUUID());
		if (a != null) {
			return a.solo ? APRETADO : NORMAL;
		}
		Golpe g = GOLPES.get(j.getUUID());
		int t = g == null ? SE_ENDEREZA : ahora() - g.desde;
		return t >= SE_ENDEREZA ? NORMAL : t < SE_ENDEREZA / 2 ? g.figura : g.figura.equals(DOBLADO) ? DE_VUELTA : NORMAL;
	}

	private static void vestir(ServerPlayer j) {
		String figura = fuera(j) ? Suelto.FUERA_DE_LA_MANO : figura(j);
		ItemStack lleva = j.getItemInHand(Feria.manoCon(j, CLAVE));
		for (ItemStack i : j.getInventory()) {
			if (es(i)) {
				Suelto.vestir(i, Feria.de(i), i == lleva ? figura : NORMAL);
			}
		}
	}

	/** El que se consiguió cuando no se podía mantener apretado. */
	private static void ponerAlDia(ServerPlayer j) {
		ItemStack i = j.getItemInHand(Feria.manoCon(j, CLAVE));
		if (!es(i) || i.has(DataComponents.CONSUMABLE)) {
			return;
		}
		ItemStack nuevo = Feria.objeto(Feria.de(i), j);
		i.set(DataComponents.CONSUMABLE, nuevo.get(DataComponents.CONSUMABLE));
		i.set(DataComponents.USE_EFFECTS, nuevo.get(DataComponents.USE_EFFECTS));
		i.set(DataComponents.LORE, nuevo.get(DataComponents.LORE));
	}

	// --- Cada tic ----------------------------------------------------------------------------------------------------------

	static void tick(MinecraftServer s) {
		int ahora = ahora();
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			UUID id = j.getUUID();
			Apreton a = APRIETAN.get(id);
			if (a != null) {
				int lleva = ahora - a.desde;
				if (!puede(j) || (a.solo ? lleva >= SOLO : !aprieta(j))) {
					soltar(j);
				} else {
					a.vacio |= lleva >= AIRE / a.tono;
				}
			} else if (!Bedrock.es(j) && aprieta(j) && !j.isShiftKeyDown() && puede(j)) {
				alSonar(j);
				apretar(j, false); // Ha vuelto a apretar antes de que acabara la espera entre un uso y otro.
			}
			Golpe g = GOLPES.get(id);
			if (g != null && ahora - g.desde >= SE_ENDEREZA) {
				GOLPES.remove(id);
				vestir(j);
			} else if (g != null && ahora - g.desde == SE_ENDEREZA / 2) {
				vestir(j);
			}
			if (CONTESTAN.getOrDefault(id, Integer.MAX_VALUE) <= ahora) {
				CONTESTAN.remove(id);
				if (puede(j) && !APRIETAN.containsKey(id) && g == null) {
					DESCANSAN.put(id, ahora + DESCANSA);
					GOLPES.put(id, new Golpe(ahora, APRETADO));
					corto(j, 0.8F);
					vestir(j);
				}
			}
			if (ahora % 10 == 0) {
				ponerAlDia(j);
			}
		}
	}

	private static boolean aprieta(ServerPlayer j) {
		return j.isUsingItem() && es(j.getUseItem());
	}

	static void salir(UUID id) {
		APRIETAN.remove(id);
		GOLPES.remove(id);
		BLANCOS.remove(id);
		CONTESTAN.remove(id);
		DESCANSAN.remove(id);
		TOMAS.keySet().removeIf(x -> x.endsWith(id.toString()));
	}

	// --- Lanzado -----------------------------------------------------------------------------------------------------------

	/** Da vueltas por el aire, chilla en cada bote y se queda panza arriba. Cualquiera le puede dar otro golpe. */
	static final class Lanzado extends Suelto {
		private static final double R = 0.17;
		private static final float ESCALA = 0.45F;
		private static final float TUMBADO = -90;
		private Vec3 p, v;
		private float rumbo, cabeceo;
		private Entity zona;
		private int espera, suena, hinchado, pisado;
		private boolean chafado;

		Lanzado(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		private AABB caja(Vec3 c) {
			return new AABB(c.x - R, c.y - R, c.z - R, c.x + R, c.y + R, c.z + R);
		}

		@Override
		protected String empezar() {
			Vec3 ojos = this.j.getEyePosition(), mira = this.j.getLookAngle();
			this.p = ojos.add(mira.scale(0.9)).add(0, -0.2, 0);
			if (this.choca(ojos, this.p).getType() != HitResult.Type.MISS || !this.nivel.noCollision(this.caja(this.p))) {
				return "Aquí no cabe";
			}
			this.v = mira.scale(0.72).add(0, 0.2, 0);
			this.rumbo = this.j.getYRot();
			this.piezas.add(new Maqueta(this.nivel, "arma/pollo_goma", "arma/pollo_goma", this.p, this.rumbo, 0, Maqueta.forma(new Quaternionf(), ESCALA), 2));
			this.zona = Maqueta.zona(this.nivel, this.p.subtract(0, 0.35, 0), 0.9F, 0.8F, ETIQUETA, JuguetesDeMano::bromas);
			this.chilla(1, 1.05F);
			return null;
		}

		/** Un chillido y un apretón. */
		private void chilla(float fuerza, float tono) {
			if (this.t < this.suena) {
				return;
			}
			this.suena = this.t + 4;
			// En los últimos botes, ya flojos, solo un pío.
			sonar(this.nivel, this.p, fuerza < 0.6F ? toma(this.j, "pollo_bote_", BOTES) : toma(this.j, "pollo_", CORTOS), Math.clamp(fuerza, 0.5F, 1), tono + this.nivel.getRandom().nextFloat() * 0.08F, SoundEvents.PARROT_IMITATE_GHAST, 1.9F);
			this.piezas.getFirst().modelo("arma/pollo_goma_3", "arma/pollo_goma");
			this.hinchado = this.t + 5;
			this.chafado = true;
		}

		@Override
		protected boolean seguir() {
			if (this.chafado && this.t >= this.hinchado) {
				this.chafado = false;
				this.piezas.getFirst().modelo("arma/pollo_goma", "arma/pollo_goma");
			}
			boolean agua = !this.nivel.getFluidState(BlockPos.containing(this.p.x, this.p.y - R * 0.4, this.p.z)).isEmpty();
			this.v = this.v.add(0, agua ? 0.05 : -0.05, 0).scale(agua ? 0.88 : 0.985);
			for (ServerPlayer q : this.nivel.players()) {
				double x = this.p.x - q.getX(), z = this.p.z - q.getZ(), lejos = Math.hypot(x, z);
				if (this.t > 10 && this.t >= this.pisado && lejos < 0.5 && Math.abs(this.p.y - q.getY()) < 0.5 && JuguetesDeMano.bromas(q)) {
					double anda = Math.min(0.5, q.getKnownMovement().horizontalDistance());
					if (anda > 0.03) {
						this.pisado = this.t + 12;
						Vec3 sale = lejos < 0.05 ? delante(q.getYRot()) : new Vec3(x / lejos, 0, z / lejos);
						this.v = this.v.add(sale.scale(0.1 + anda)).add(0, 0.16, 0);
						this.chilla(0.8F, 1);
					}
				}
			}
			if (this.v.length() > 1.3) {
				this.v = this.v.normalize().scale(1.3);
			}
			Vec3 anda = Entity.collideBoundingBox(CollisionContext.empty(), this.v, this.caja(this.p), this.nivel, List.of());
			boolean x = Math.abs(anda.x - this.v.x) > 1.0E-5, y = Math.abs(anda.y - this.v.y) > 1.0E-5, z = Math.abs(anda.z - this.v.z) > 1.0E-5;
			double golpe = Math.max(x ? Math.abs(this.v.x) : 0, Math.max(y ? Math.abs(this.v.y) : 0, z ? Math.abs(this.v.z) : 0));
			if (golpe > 0.09) {
				this.chilla((float) golpe * 2.6F, 0.9F + (float) Math.min(0.3, golpe * 0.3));
			}
			boolean suelo = y && this.v.y < 0;
			this.v = new Vec3(x ? -this.v.x * 0.55 : this.v.x, y ? Math.abs(this.v.y) < 0.09 ? 0 : -this.v.y * 0.72 : this.v.y, z ? -this.v.z * 0.55 : this.v.z);
			if (suelo) {
				this.v = this.v.multiply(0.78, 1, 0.78);
			}
			this.p = this.p.add(anda);
			this.girar(suelo && this.v.y == 0);
			this.zona.setPos(this.p.subtract(0, 0.35, 0));
			this.zona.needsSync |= this.t % 2 == 0 && anda.lengthSqr() > 1.0E-6;
			return true;
		}

		/** En el aire da volteretas hacia donde va; en el suelo se tumba. */
		private void girar(boolean quieto) {
			if (quieto) {
				this.cabeceo += Mth.wrapDegrees(TUMBADO - this.cabeceo) * 0.4F;
			} else {
				float gira = (float) Math.min(44, 12 + this.v.length() * 36);
				this.cabeceo = Mth.wrapDegrees(this.cabeceo + (this.v.dot(delante(this.rumbo)) < 0 ? -gira : gira));
			}
			// Una figura de Java no pasa de los noventa grados: la voltereta se la da su forma.
			this.piezas.getFirst().enBedrock(0, 0, this.cabeceo).ir(this.p, this.rumbo, 0);
			this.piezas.getFirst().forma(Maqueta.forma(new Quaternionf().rotationX(this.cabeceo * Mth.DEG_TO_RAD), ESCALA), 2);
		}

		@Override
		protected void tocar(ServerPlayer quien, Entity cual, boolean golpe) {
			if (!golpe && quien == this.j) {
				this.recoger("&fHas recogido: &e" + this.objeto.nombre());
				return;
			}
			if (this.t < this.espera) {
				return;
			}
			this.espera = this.t + 4;
			Vec3 mira = quien.getLookAngle();
			this.v = new Vec3(mira.x * 0.85, Math.max(0.32, mira.y * 0.7 + 0.32), mira.z * 0.85);
			this.rumbo = quien.getYRot();
			this.suena = 0;
			this.chilla(1, 1);
			plumas(this.nivel, this.p, 4);
		}

		@Override
		protected List<Entity> zonas() {
			return this.zona == null ? List.of() : List.of(this.zona);
		}

		@Override
		protected void alTerminar() {
			this.zona.discard();
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}
}
