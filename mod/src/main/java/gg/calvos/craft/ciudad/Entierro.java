package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Fiestas;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * El Entierro de la Sardina, el final de la historia de Carnaval (ver {@link Fiestas}): un cortejo entra por el puente sur, deja la sardina en la hoguera y la cosa acaba en el cielo.
 * Empieza cuando llega alguien a quien le toca verlo, a la hora que sea; quien llega mientras tanto se une. La ven todos los que están en la plaza.
 */
public final class Entierro {
	/** Por dónde va el cortejo, de sur a norte, y dónde está la hoguera, entre la fuente y el sitio donde se aparece. */
	private static final double X = 0.5, Y = 75, SALE = 33, LLEGA = 10, HOGUERA = 5.5;
	private static final double CERCA = 20, PUBLICO = 60;
	/** Los tics en los que pasa cada cosa: llega el cortejo, prende la hoguera, despega, estalla y termina. */
	private static final int PARA = 340, PRENDE = 385, DESPEGA = 560, ESTALLA = 606, FIN = 760;
	private static final int PASO = 2;
	private static final float HOMBROS = 1.95F;
	private static final String[] TROZOS = {"carnaval/sardina_cabeza", "carnaval/sardina_lomo", "carnaval/sardina_cola"};
	/** El centro de cada trozo está a esto del de la sardina. */
	private static final double ENTRE = 1.25;
	private static final Brightness LUZ = new Brightness(13, 15);

	/** Quién va en el cortejo: a qué lado, a cuánto del centro de las andas y qué lleva en la mano. */
	private record Puesto(String quien, double lado, double atras) {
	}

	private static final List<Puesto> CORTEJO = List.of(
		new Puesto("vito", -0.85, -1.15), new Puesto("roque", 0.85, -1.15), new Puesto("casilda", -0.85, 1.15), new Puesto("fausto", 0.85, 1.15), new Puesto("lola", 0, 3.4)
	);

	private record Frase(int t, String quien, String dice) {
	}

	private static final List<Frase> FRASES = List.of(
		new Frase(30, "Vito", "Era joven. Salió del horno el lunes."), new Frase(95, "Amparo", "Y muy luminosa. Hubo dos ofertas."), new Frase(160, "Casilda", "Llorad en orden, que luego hay estofado."),
		new Frase(225, "Roque", "Concha y yo lo sentimos mucho."), new Frase(290, "Lola", "Un minuto de silencio. Bueno, medio, que esto pesa."), new Frase(PRENDE + 15, "Vito", "Adiós, bonita. Nunca te pusieron piña."),
		new Frase(PRENDE + 80, "Casilda", "Huele que alimenta."), new Frase(PRENDE + 130, "Fausto", "Oye, Vito. Puede que me quedara un cohete dentro."), new Frase(ESTALLA + 45, "Vito", "¡Se suponía que era un entierro!"),
		new Frase(ESTALLA + 105, "Fausto", "¡Burp! Pues ha sido un despegue precioso.")
	);

	/** La marcha fúnebre de Chopin, en clics de bloque musical: cuándo y qué nota. Dura {@link #COMPASES} tics. */
	private static final int[][] MARCHA = {{0, 16}, {16, 16}, {28, 16}, {32, 16}, {48, 19}, {60, 18}, {64, 18}, {76, 16}, {80, 16}, {92, 15}, {96, 16}};
	private static final int COMPASES = 112;
	/** Lo que suena al estallar. */
	private static final int[][] CHARANGA = {{0, 10}, {4, 14}, {8, 17}, {12, 22}, {20, 17}, {24, 22}, {32, 19}, {36, 19}, {40, 17}, {44, 15}, {48, 14}, {52, 17}, {56, 10}, {64, 22}, {64, 14}};

	/** Quién ve los gráficos del servidor, quién no y quién juega en Bedrock: cada figura existe una vez por cada grupo que haya en la plaza. */
	private static final class Actor {
		final Puesto puesto;
		final List<Entity> cuerpos = new ArrayList<>();

		Actor(Puesto p) {
			this.puesto = p;
		}
	}

	private static Entierro escena;
	private static int convocada = -1, descanso;

	private final ServerLevel nivel;
	private final List<Actor> actores = new ArrayList<>();
	private final List<Adorno.Figura> sardina = new ArrayList<>();
	private final List<FigurasBedrock.Ancla> deBedrock = new ArrayList<>();
	private final List<Entity> utiles = new ArrayList<>();
	private Adorno.Figura andas, pez, tabla;
	private FigurasBedrock.Ancla andasBedrock;
	private final List<Llamarada> llamas = new ArrayList<>();
	private final Set<UUID> presentes = new HashSet<>();
	private int t;

	private Entierro(ServerLevel nivel) {
		this.nivel = nivel;
		for (Puesto p : CORTEJO) {
			this.actores.add(this.actor(p));
		}
		this.montar();
		this.colocar(SALE);
	}

	// --- Cuándo -------------------------------------------------------------------------------------------

	/** Donde se espera al cortejo. */
	public static Vec3 donde() {
		return new Vec3(X, Y, 14);
	}

	private static boolean cerca(ServerPlayer j, double radio) {
		return j.level() == j.level().getServer().overworld() && Math.hypot(j.getX() - X, j.getZ() - 14) < radio && Math.abs(j.getY() - Y) < 16;
	}

	public static boolean cerca(ServerPlayer j) {
		return cerca(j, CERCA);
	}

	/** El del día grande: empieza solo, dentro de esos tics, aunque nadie esté en esa parte de la historia. */
	public static void convocar(int tics) {
		convocada = tics;
	}

	public static void cancelar() {
		convocada = -1;
		if (escena != null) {
			escena.quitar();
			escena = null;
		}
	}

	public static void tick(ServerLevel nivel) {
		if (convocada > 0) {
			convocada--;
		}
		if (escena != null) {
			if (escena.seguir()) {
				return;
			}
			List<ServerPlayer> vistos = nivel.getPlayers(j -> escena.presentes.contains(j.getUUID()) && cerca(j, PUBLICO));
			escena.quitar();
			escena = null;
			descanso = 60;
			vistos.forEach(Fiestas::despedida);
			return;
		}
		if (descanso > 0) {
			descanso--;
			return;
		}
		if (convocada == 0 || convocada < 0 && nivel.getServer().getTickCount() % 10 == 0 && !nivel.getPlayers(j -> cerca(j) && Fiestas.espera(j)).isEmpty()) {
			convocada = -1;
			if (nivel.isPositionEntityTicking(BlockPos.containing(X, Y, SALE)) && nivel.isPositionEntityTicking(BlockPos.containing(X, Y, HOGUERA))) {
				escena = new Entierro(nivel);
			}
		}
	}

	// --- Quién sale ------------------------------------------------------------------------------------------

	private boolean hay(Predicate<ServerPlayer> cuales) {
		return !this.nivel.getPlayers(j -> cerca(j, PUBLICO + 40) && cuales.test(j)).isEmpty();
	}

	private <E extends Entity> E salir(E e, double x, double y, double z) {
		e.setPos(x, y, z);
		Vida.pasajera(this.nivel, e);
		this.utiles.add(e);
		return e;
	}

	private Actor actor(Puesto p) {
		Actor a = new Actor(p);
		double x = X + p.lado, z = SALE + p.atras;
		ItemStack lleva = p.quien.equals("lola") ? new ItemStack(Items.GOAT_HORN) : ItemStack.EMPTY;
		if (this.hay(Adorno::conGraficos)) {
			Adorno.Muneco m = new Adorno.Muneco(this.nivel, null, Vida.ETIQUETA, "{texture:\"calvoscraft:entity/vecino_" + p.quien + "\",model:\"wide\"}", Adorno::conGraficos);
			ItemStack cabeza = new ItemStack(Items.PAPER);
			cabeza.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("calvoscraft", "vecinos/" + p.quien));
			m.setItemSlot(EquipmentSlot.HEAD, cabeza);
			m.setItemSlot(EquipmentSlot.MAINHAND, lleva);
			m.mirar(180);
			a.cuerpos.add(this.salir(m, x, Y, z));
		}
		if (this.hay(Adorno::sencillo)) {
			a.cuerpos.add(this.salir(Vecinos.sencillo(this.nivel, p.quien, Vida.ETIQUETA), x, Y, z));
		}
		if (this.hay(Adorno::esBedrock)) {
			FigurasBedrock.Persona b = new FigurasBedrock.Persona(this.nivel, p.quien, Vida.ETIQUETA);
			b.mirar(180, 180, 0);
			a.cuerpos.add(this.salir(b, x, Y, z));
		}
		return a;
	}

	private Adorno.Figura figura(String modelo, ItemStack delJuego, Predicate<ServerPlayer> ve) {
		Adorno.Figura f = new Adorno.Figura(this.nivel, modelo, ve);
		if (delJuego != null) {
			f.setItemStack(delJuego);
		}
		f.setBrightnessOverride(LUZ);
		f.setPosRotInterpolationDuration(PASO + 1);
		f.setViewRange(3);
		return this.salir(f, X, Y + HOMBROS, SALE);
	}

	private void montar() {
		if (this.hay(Adorno::conGraficos)) {
			this.andas = this.figura("carnaval/andas", null, Adorno::conGraficos);
			this.andas.setTransformation(Adorno.forma(0, 0, 0, norte(), 1.5F));
			for (String trozo : TROZOS) {
				this.sardina.add(this.figura(trozo, null, Adorno::conGraficos));
			}
			Adorno.Figura f = this.figura("carnaval/hoguera", null, Adorno::conGraficos);
			f.setTransformation(Adorno.forma(0, 0, 0, norte(), 1.3F));
			f.setPos(X, Y + 0.98, HOGUERA);
		}
		if (this.hay(Adorno::sencillo)) {
			this.tabla = this.figura("obra", new ItemStack(Items.DARK_OAK_SLAB), Adorno::sencillo);
			this.tabla.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf(), 1.8F, 0.5F, 3.4F));
			this.pez = this.figura("obra", new ItemStack(Items.COD), Adorno::sencillo);
			this.figura("obra", new ItemStack(Items.CAMPFIRE), Adorno::sencillo).setPos(X, Y + 0.9, HOGUERA);
		}
		if (this.hay(Adorno::esBedrock)) {
			this.andasBedrock = this.ancla("carnaval/andas", X, Y + HOMBROS, SALE);
			for (String trozo : TROZOS) {
				this.deBedrock.add(this.ancla(trozo, X, Y + HOMBROS, SALE));
			}
			this.ancla("carnaval/hoguera", X, Y + 0.98, HOGUERA);
		}
		this.postura(0, 0);
	}

	private FigurasBedrock.Ancla ancla(String modelo, double x, double y, double z) {
		return this.salir(new FigurasBedrock.Ancla(this.nivel, "obra").con("cual", FigurasBedrock.obra(modelo)).con("giro", 0), x, y, z);
	}

	/** Los modelos miran al norte y el juego los pone de espaldas. */
	private static Quaternionf norte() {
		return new Quaternionf().rotateY((float) Math.PI);
	}

	/** Cómo está la sardina alrededor de su centro. @param grados lo que levanta la cabeza; @param tics lo que tarda en ponerse así */
	private void postura(float grados, int tics) {
		Quaternionf q = new Quaternionf().rotateX((float) Math.toRadians(grados)).mul(norte());
		for (int i = 0; i < this.sardina.size(); i++) {
			Vector3f v = new Vector3f(0, 0, (float) ((1 - i) * ENTRE)).rotate(q);
			this.sardina.get(i).mover(new Transformation(v, q, new Vector3f(1), null), tics);
		}
		if (this.pez != null) {
			this.pez.mover(new Transformation(new Vector3f(), new Quaternionf().rotateX((float) Math.toRadians(grados)).rotateY((float) Math.PI / 2).rotateZ((float) Math.toRadians(45)), new Vector3f(2.6F), null), tics);
		}
	}

	/** Lleva la sardina a ese sitio. */
	private void llevar(double y, double z) {
		this.sardina.forEach(f -> f.setPos(X, y, z));
		if (this.pez != null) {
			this.pez.setPos(X, y + 0.2, z);
		}
		for (int i = 0; i < this.deBedrock.size(); i++) {
			this.deBedrock.get(i).mover(X, y, z + (i - 1) * ENTRE);
		}
	}

	private void colocar(double z) {
		for (Actor a : this.actores) {
			for (Entity e : a.cuerpos) {
				e.setPos(X + a.puesto.lado, Y, z + a.puesto.atras);
			}
		}
		if (this.andas != null) {
			this.andas.setPos(X, Y + HOMBROS, z);
		}
		if (this.tabla != null) {
			this.tabla.setPos(X, Y + HOMBROS, z);
		}
		if (this.andasBedrock != null) {
			this.andasBedrock.mover(X, Y + HOMBROS, z);
		}
		this.llevar(Y + HOMBROS + SOBRE, z);
	}

	/** Lo que sube el centro de la sardina sobre el de las andas. */
	private static final double SOBRE = 0.75;

	// --- Cada tic --------------------------------------------------------------------------------------------

	private List<ServerPlayer> publico() {
		return this.nivel.getPlayers(j -> cerca(j, PUBLICO));
	}

	/** @return si aún no ha terminado */
	private boolean seguir() {
		this.t++;
		if (this.t < DESPEGA && this.t % 10 == 0) {
			this.publico().stream().filter(j -> cerca(j, CERCA + 8)).forEach(j -> this.presentes.add(j.getUUID()));
		}
		for (Frase f : FRASES) {
			if (f.t == this.t) {
				this.publico().forEach(j -> j.sendSystemMessage(Texto.de("&6" + f.quien + "&f: «" + f.dice + "»"), true));
			}
		}
		this.musica();
		if (this.t <= PARA) {
			if (this.t % PASO == 0) {
				this.colocar(SALE + (LLEGA - SALE) * this.t / PARA);
			}
		} else if (this.t <= PRENDE) {
			this.posar((this.t - PARA) / (double) (PRENDE - PARA));
		} else if (this.t < DESPEGA) {
			this.arder();
		} else if (this.t <= ESTALLA) {
			this.subir(this.t - DESPEGA);
		} else {
			this.celebrar(this.t - ESTALLA);
		}
		this.llamas.removeIf(l -> {
			boolean fin = l.tick();
			if (fin) {
				l.quitar();
			}
			return fin;
		});
		return this.t < FIN;
	}

	/** De los hombros a la leña. */
	private void posar(double k) {
		if (this.t % PASO == 0) {
			double s = k * k * (3 - 2 * k);
			this.llevar(Mth.lerp(s, Y + HOMBROS + SOBRE, Y + LENA) + Math.sin(Math.PI * s) * 0.9, Mth.lerp(s, LLEGA, HOGUERA));
		}
		if (this.t == PRENDE) {
			this.nivel.playSound(null, BlockPos.containing(X, Y, HOGUERA), SoundEvents.FLINTANDSTEEL_USE, SoundSource.AMBIENT, 1.5F, 0.8F);
			this.nivel.playSound(null, BlockPos.containing(X, Y, HOGUERA), SoundEvents.BLAZE_SHOOT, SoundSource.AMBIENT, 1.2F, 0.7F);
		}
	}

	private static final double LENA = 2.35;

	private void arder() {
		int q = this.t - PRENDE;
		if (q % 7 == 0) {
			double a = q * 2.4, r = 0.35 + this.nivel.getRandom().nextDouble() * 0.75;
			this.llamas.add(new Llamarada(this.nivel, X + Math.cos(a) * r, Y + 0.4, HOGUERA + Math.sin(a) * r, q * 47 % 360));
		}
		if (q % 3 == 0) {
			this.nivel.sendParticles(ParticleTypes.FLAME, X, Y + 1.2, HOGUERA, 7, 0.7, 0.4, 0.8, 0.03);
			this.nivel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, X, Y + 3.2, HOGUERA, 1, 0.5, 0.3, 0.6, 0.02);
			this.nivel.sendParticles(ParticleTypes.LAVA, X, Y + 1.6, HOGUERA, 1, 0.4, 0.2, 0.5, 0);
		}
		if (q % 25 == 0) {
			this.nivel.playSound(null, BlockPos.containing(X, Y, HOGUERA), SoundEvents.CAMPFIRE_CRACKLE, SoundSource.AMBIENT, 2, 0.9F);
		}
		int faltan = DESPEGA - this.t;
		// El pitido, cada vez más seguido: lo que se había dejado Fausto dentro.
		if (faltan < 50 && faltan % (faltan > 24 ? 8 : 4) == 0) {
			this.suena(SoundEvents.NOTE_BLOCK_BIT.value(), 1.2F, faltan > 24 ? 1.5F : 2);
		}
		if (faltan == 22) {
			this.postura(78, 18);
		}
	}

	private static double altura(int k) {
		return Y + LENA + 0.6 + 0.0125 * k * k;
	}

	private void subir(int k) {
		if (k == 0) {
			this.nivel.playSound(null, BlockPos.containing(X, Y + 2, HOGUERA), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT, 4, 0.7F);
			this.nivel.playSound(null, BlockPos.containing(X, Y + 2, HOGUERA), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.AMBIENT, 1.2F, 1.5F);
			this.nivel.sendParticles(ParticleTypes.CLOUD, X, Y + 1, HOGUERA, 50, 1, 0.3, 1, 0.12);
		}
		double y = altura(k);
		if (this.t % PASO == 0) {
			this.llevar(y, HOGUERA);
		}
		this.nivel.sendParticles(ParticleTypes.FLAME, true, true, X, y - 2, HOGUERA, 8, 0.15, 0.5, 0.15, 0.03);
		this.nivel.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, X, y - 3, HOGUERA, 1, 0.1, 0.4, 0.1, 0.01);
		this.nivel.sendParticles(ParticleTypes.FIREWORK, true, true, X, y - 2, HOGUERA, 3, 0.2, 0.5, 0.2, 0.05);
		if (this.t == ESTALLA) {
			this.estallar(y);
		}
	}

	private void estallar(double y) {
		this.sardina.forEach(Entity::discard);
		this.deBedrock.forEach(Entity::discard);
		if (this.pez != null) {
			this.pez.discard();
		}
		this.nivel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, X, y, HOGUERA, 1, 0, 0, 0, 0);
		this.nivel.sendParticles(ParticleTypes.FIREWORK, true, true, X, y, HOGUERA, 160, 0.4, 0.4, 0.4, 0.35);
		AdornosFiesta.confeti(this.nivel, new Vec3(X, y, HOGUERA), 40, 3.5);
		this.nivel.playSound(null, BlockPos.containing(X, Y + 12, HOGUERA), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.AMBIENT, 6, 0.8F);
	}

	private static final int[][] FUEGOS = {{0xFF4D6D, 0xFFC62E}, {0x2EC4B6, 0xFFFFFF}, {0x8E5BE8, 0xFF9EC6}, {0xFFC62E, 0xFF8A3D}, {0x4DA3FF, 0xFFFFFF}};

	private void celebrar(int k) {
		if (k <= 90 && k % 9 == 1) {
			int i = k / 9;
			double a = i * 2.4;
			Vec3 sale = new Vec3(X + Math.cos(a) * 9, Y + 8, 10 + Math.sin(a) * 7);
			Fiestas.cohete(this.nivel, sale, new Vec3(Math.cos(a) * 0.08, 0.42, Math.sin(a) * 0.08), i % 4 == 2 ? 2 : i % 2, FUEGOS[i % FUEGOS.length]);
		}
		if (k % 6 == 0 && k < 130) {
			AdornosFiesta.confeti(this.nivel, new Vec3(X, Y + 9, 11), 5, 7);
		}
	}

	private void suena(SoundEvent s, float volumen, float tono) {
		this.nivel.playSound(null, BlockPos.containing(X, Y + 1, 12), s, SoundSource.RECORDS, volumen, tono);
	}

	private static float tono(int nota) {
		return (float) Math.pow(2, (nota - 12) / 12.0);
	}

	private void musica() {
		if (this.t < PARA) {
			int m = this.t % COMPASES;
			for (int[] n : MARCHA) {
				if (n[0] == m) {
					this.suena(SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 2, tono(n[1]));
					this.suena(SoundEvents.NOTE_BLOCK_HARP.value(), 1.2F, tono(n[1] - 12));
				}
			}
			if (m % 16 == 0) {
				this.suena(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 2, 0.6F);
			}
		} else if (this.t >= ESTALLA + 12) {
			for (int[] n : CHARANGA) {
				if (n[0] == this.t - ESTALLA - 12) {
					this.suena(SoundEvents.NOTE_BLOCK_BIT.value(), 1, tono(n[1]));
					this.suena(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2F, tono(n[1]));
				}
			}
		}
	}

	private void quitar() {
		this.utiles.forEach(Entity::discard);
		this.llamas.forEach(Llamarada::quitar);
	}
}
