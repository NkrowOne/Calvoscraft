package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Esbirro;
import gg.calvos.craft.ciudad.Esbirro.Quien;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Los esbirros: los tres jefes de la guardia del Rey Creeper, de uno en uno y en un orden que cambia, cada uno con su tropa. Después vuelven los dos primeros a la vez.
 * El Alcaide es lento y se tapa con una puerta, la Saetera no deja que se le acerquen y el Verdugo no para quieto. Todos tienen un momento en el que reciben el doble de daño.
 */
final class Esbirros extends Patio {
	private static final int DURA = 14 * 60 * 20;
	/** Salud de cada jefe: una parte fija y otra por cada jugador. */
	private static final int AGUANTE = 25, POR_JUGADOR = 22;
	/** Con qué parte de su salud vuelven los dos del final, y con cuál se levanta el que cae si el otro aguanta. */
	private static final double VUELVEN = 0.45, SE_LEVANTA = 0.25;
	/** Lo que hay para derribar al segundo antes de que se levante el primero. */
	private static final int JUNTOS = 20 * 20;
	private static final int REFUERZOS = 25 * 20;
	/** Lo que tarda la Saetera en soltar la primera flecha de la ráfaga. */
	private static final int RAFAGA = 20;
	/** Lo que tarda en desaparecer un jefe derrotado. */
	private static final int YACE = 55;
	private static final double MAZA = 3.4, BARRIDO = 4.2, TAJO = 4.6, SALTO = 3.6, FLECHA = 2.6;
	/** La punta de la flecha cuando la Saetera apunta: a su izquierda, en alto y por delante. Sale de la postura de generar_esbirros.py. */
	private static final Vec3 ARCO = new Vec3(1.1, 4.15, 2.6);
	private static final String[] FRASES = {
		"%s ha acabado en el calabozo. Por partes.", "%s se ha llevado una paliza de la hostia.", "A %s le han hecho la raya al medio. Con un hacha.",
		"%s dijo «yo distraigo al grande». Y lo distrajo.", "%s tiene más agujeros que un colador.", "%s ha parado el golpe con los dientes."
	};

	/** Lo que tiene cada jefe: cómo se llama, qué dice y a quién manda. */
	private enum Ficha {
		ALCAIDE("el Alcaide", "&a", "Guarda los calabozos", "¿Quién coño ha dejado abierta la puerta del patio? Da igual. Celdas hay para todos.",
			"Ay, mis riñones… Decidle al rey que me cojo la baja.", "¿Que estaba muerto? Estaba echando la siesta, gilipollas.", SoundEvents.ZOMBIE_HURT, List.of(Clase.ZOMBI, Clase.ZOMBI, Clase.MOMIA)),
		SAETERA("la Saetera", "&b", "Manda sobre los arqueros", "Desde aquí os veo hasta los piojos. Corred un poco, que así tiene más gracia.",
			"Me habéis roto el arco. Y dos costillas, pero lo del arco jode más.", "Tengo doscientos seis huesos y os guardo rencor con cada uno.", SoundEvents.SKELETON_HURT, List.of(Clase.ESQUELETO, Clase.ARANA, Clase.ARANA)),
		VERDUGO("el Verdugo", "&c", "Dirige la guardia real", "Me pagan por cabeza. Hoy ceno marisco.",
			"Me cago en… con lo que cuesta afilar esto.", "He perdido la cabeza un momento. Ahora os toca a vosotros.", SoundEvents.VINDICATOR_HURT, List.of(Clase.GUARDIA, Clase.VERDUGO));

		final String nombre, color, cargo, entra, cae, vuelve;
		final SoundEvent duele;
		final List<Clase> tropa;

		Ficha(String nombre, String color, String cargo, String entra, String cae, String vuelve, SoundEvent duele, List<Clase> tropa) {
			this.nombre = nombre;
			this.color = color;
			this.cargo = cargo;
			this.entra = entra;
			this.cae = cae;
			this.vuelve = vuelve;
			this.duele = duele;
			this.tropa = tropa;
		}

		/** Al principio de una frase. */
		String mayuscula() {
			return Character.toUpperCase(this.nombre.charAt(0)) + this.nombre.substring(1);
		}

		static Ficha de(Quien q) {
			return valueOf(q.name());
		}
	}

	private enum Etapa {
		PAUSA, ENTRADA, PELEA
	}

	private enum Hace {
		ANDA, MAZA, CLAVADO, ABRE, GIRA, MAREO, CUBRE, APUNTA, LLUVIA, RAFAGA, TAJO, SALTO, POSA, CAIDO
	}

	/** Uno de los jefes, mientras está en el patio. */
	private static final class Jefe {
		final Esbirro cuerpo;
		final Ficha ficha;
		final double total;
		double vida;
		Hace hace = Hace.ANDA;
		/** Lo último que hizo, para no repetirse. */
		Hace antes = Hace.ANDA;
		/** Cuándo empezó y cuánto dura lo que hace. */
		int desde, dura = 40;
		Jugador objetivo;
		float giro;
		/** Hacia dónde va lo que hace, o dónde va a caer. */
		double vx, vz, dx, dz;
		/** Cuántas veces lo ha repetido. */
		int veces;
		int salta;
		/** En qué tic se oye su rugido. */
		int ruge;
		/** A quién le ha dado y cuándo. */
		final Map<Jugador, Integer> golpeados = new HashMap<>();

		Jefe(Esbirro cuerpo, double total, double vida) {
			this.cuerpo = cuerpo;
			this.ficha = Ficha.de(cuerpo.quien());
			this.total = total;
			this.vida = vida;
		}

		boolean furioso() {
			return this.vida < this.total * 0.5;
		}

		boolean es(Quien q) {
			return this.cuerpo.quien() == q;
		}

		/** Si recibe el doble de daño. */
		boolean abierto() {
			return this.hace == Hace.CLAVADO || this.hace == Hace.MAREO;
		}
	}

	/** El suelo que se levanta alrededor de la bola del Alcaide: se esquiva de un salto. */
	private record Onda(Jefe de, double x, double z, int nace, Set<Jugador> dados) {
	}

	/** Flechas que caen sobre un círculo. */
	private record Lluvia(Jefe de, double x, double z, int nace, List<Arrow> flechas) {
	}

	private final List<Quien> orden = new ArrayList<>(List.of(Quien.values()));
	/** Los que están en el patio. */
	private final List<Jefe> jefes = new ArrayList<>();
	/** Los ya derrotados, hasta que desaparecen, y cuándo. */
	private final Map<Jefe, Integer> yacen = new HashMap<>();
	private final List<Onda> ondas = new ArrayList<>();
	private final List<Lluvia> lluvias = new ArrayList<>();
	private Etapa etapa = Etapa.PAUSA;
	/** Cuándo empezó la etapa. */
	private int entra;
	/** Del uno al tres, un jefe cada vez; el cuatro, los dos que vuelven. */
	private int acto;
	private int superadas;
	private int refuerzo;
	private boolean gana;

	Esbirros(ServerLevel nivel) {
		super(Tipo.ESBIRROS, nivel);
	}

	// --- Lo que pide el patio -----------------------------------------------------------------------------

	@Override
	boolean gana() {
		return this.gana;
	}

	@Override
	int superadas() {
		return this.superadas;
	}

	@Override
	int porParte() {
		return 20;
	}

	@Override
	String balance(boolean gana, int n) {
		if (gana) {
			return "&fHabéis derrotado a los tres jefes de la guardia. ";
		}
		return "&fLa guardia del Rey Creeper resiste. " + (this.superadas == 0 ? "" : this.superadas == 1 ? "Habéis derrotado a un jefe. " : this.superadas == 2 ? "Habéis derrotado a dos jefes. " : "Os ha faltado derribar a los dos últimos. ");
	}

	@Override
	int dureza() {
		return Math.max(1, this.acto);
	}

	@Override
	boolean esJefe(Entity e) {
		return this.jefe(e) != null;
	}

	private Jefe jefe(Entity e) {
		return this.jefes.stream().filter(q -> q.cuerpo.es(e)).findFirst().orElse(null);
	}

	@Override
	ItemStack arma() {
		return util(Items.IRON_SWORD, "&fEspada", "&7Atácalos cuando se queden mareados o con el arma clavada: el doble de daño");
	}

	@Override
	void preparar() {
		this.limpiar();
		this.ponerRejas();
		Collections.shuffle(this.orden, new java.util.Random(this.azar.nextLong()));
	}

	private void decir(Ficha quien, String que) {
		this.dentro().forEach(p -> p.j.sendSystemMessage(Texto.de(quien.color + "&l" + quien.mayuscula() + "&7: &f" + que)));
	}

	// --- El orden de la pelea -----------------------------------------------------------------------------

	private boolean finalDoble() {
		return this.acto == 4;
	}

	private void pasar(Etapa a) {
		this.etapa = a;
		this.entra = this.t;
	}

	@Override
	void tick() {
		if (this.t == 1) {
			this.son = Math.max(1, (int) this.jugaban());
			this.pasar(Etapa.PAUSA);
		}
		int va = this.t - this.entra;
		switch (this.etapa) {
			case PAUSA -> {
				if (va >= PAUSA) {
					this.llamar();
				}
			}
			case ENTRADA -> this.entrar(va);
			case PELEA -> {
				this.reforzar();
				for (Jefe q : List.copyOf(this.jefes)) {
					this.flechazos(q.cuerpo.caja());
					this.actuar(q);
				}
				this.separar();
			}
		}
		this.ondas.removeIf(this::correr);
		this.lluvias.removeIf(this::llover);
		this.mandar();
		this.cuidar();
		this.rejas.forEach(Reja::tick);
		this.mover();
	}

	private void mover() {
		this.jefes.forEach(q -> q.cuerpo.tick());
		this.yacen.entrySet().removeIf(e -> {
			Esbirro c = e.getKey().cuerpo;
			c.tick();
			if (this.t - e.getValue() < YACE) {
				return false;
			}
			this.polvo(ParticleTypes.POOF, new Vec3(c.x(), this.suelo + 1.6, c.z()), 50, 1.6, 0.6, 0.06);
			c.quitar();
			return true;
		});
	}

	/** Se abre el portón para el siguiente. */
	private void llamar() {
		this.acto++;
		List<Quien> van = this.finalDoble() ? this.orden.subList(0, 2) : List.of(this.orden.get(this.acto - 1));
		double total = AGUANTE + POR_JUGADOR * this.son;
		for (int i = 0; i < van.size(); i++) {
			Jefe q = new Jefe(new Esbirro(this.nivel, van.get(i), this.cx, this.suelo + 1, -29 - 5 * i), total, this.finalDoble() ? total * VUELVEN : total);
			this.jefes.add(q);
			this.decir(q.ficha, this.finalDoble() ? q.ficha.vuelve : q.ficha.entra);
		}
		this.rejas.getFirst().abierta = true;
		Ficha f = this.jefes.getFirst().ficha;
		this.dentro().forEach(p -> Juegos.titulo(p.j, this.finalDoble() ? "&6&l¡Vuelven dos!" : f.color + "&l" + f.mayuscula(), "&f" + (this.finalDoble() ? "Derribadlos casi a la vez" : f.cargo), 5, 50, 10));
		this.suena(SoundEvents.RAID_HORN.value(), 0.8F);
		this.pasar(Etapa.ENTRADA);
	}

	/** Cruzan el portón, uno detrás de otro, y se colocan. */
	private void entrar(int va) {
		if (va < 30) {
			return;
		}
		boolean todos = true;
		for (int i = 0; i < this.jefes.size(); i++) {
			Jefe q = this.jefes.get(i);
			double z = Math.min(-13, q.cuerpo.z() + 0.24), lado = this.jefes.size() == 1 ? 0 : i == 0 ? -6 : 6;
			q.cuerpo.llevar(this.cx + lado * Mth.clamp((z + 21) / 8, 0, 1), this.suelo + 1, z, 0);
			if (z < -13) {
				todos = false;
				if (va % 9 == 0) {
					this.pisar(q, 2, 0.6F);
				}
			}
		}
		if (!todos) {
			return;
		}
		this.rejas.getFirst().abierta = false;
		for (int i = 1; i < 4; i++) {
			this.rejas.get(i).abierta = true;
		}
		for (Jefe q : this.jefes) {
			this.parar(q, "ruge");
			q.ruge = this.t + q.cuerpo.hasta("ruge");
		}
		this.pasar(Etapa.PELEA);
		this.traer(2 + (int) Math.round(this.son * (this.finalDoble() ? 0.4 : 0.6)));
	}

	/** El rugido con el que empieza, que aparta a quien esté cerca. */
	private void rugir(Jefe q) {
		this.sonido(q.cuerpo.x(), q.cuerpo.z(), SoundEvents.RAVAGER_ROAR, 1.6F, q.es(Quien.SAETERA) ? 1.5F : 0.8F);
		for (Jugador p : this.vivos()) {
			if (hasta(q, p) < 7) {
				empujar(p, p.j.getX() - q.cuerpo.x(), p.j.getZ() - q.cuerpo.z(), 1, 0.4);
			}
		}
	}

	private void pisar(Jefe q, float fuerza, float tono) {
		this.sonido(q.cuerpo.x(), q.cuerpo.z(), q.es(Quien.SAETERA) ? SoundEvents.SKELETON_STEP : SoundEvents.RAVAGER_STEP, fuerza, tono);
		if (!q.es(Quien.SAETERA)) {
			this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()), pies(q), 12, 1, 0.1, 0.1);
		}
	}

	/** Cada jefe trae a los suyos. */
	private void traer(int n) {
		for (int i = 0; i < n; i++) {
			this.cola.add(this.una(this.jefes.get(i % this.jefes.size()).ficha.tropa));
		}
		this.refuerzo = this.t + REFUERZOS;
	}

	private void reforzar() {
		if (this.t % 18 == 0) {
			this.soltar(1 + this.son / 7);
		}
		if (this.t < this.refuerzo) {
			return;
		}
		int caben = 3 + (int) (this.son * 1.2) - this.tropa.size() - this.cola.size(), n = Math.min(caben, 1 + (int) Math.round(this.son * 0.45));
		this.refuerzo = this.t + REFUERZOS;
		if (n > 0) {
			this.traer(n);
			this.suena(SoundEvents.RAID_HORN.value(), 1.3F);
		}
	}

	/** Se queda sin salud. En el final solo cuenta si cae también el otro. */
	private void derribar(Jefe q) {
		q.vida = 0;
		q.cuerpo.mirar(null);
		this.sonido(q.cuerpo.x(), q.cuerpo.z(), SoundEvents.RAVAGER_DEATH, 1.6F, q.es(Quien.SAETERA) ? 1.4F : 0.8F);
		this.polvo(ParticleTypes.EXPLOSION, pies(q).add(0, 2, 0), 4, 0.8, 0.8, 0);
		q.cuerpo.llevar(q.cuerpo.x(), this.suelo + 1, q.cuerpo.z(), q.giro);
		if (this.finalDoble() && this.jefes.stream().anyMatch(o -> o.vida > 0)) {
			this.pasar(q, Hace.CAIDO, JUNTOS);
			Jefe otro = this.jefes.stream().filter(o -> o.vida > 0).findFirst().orElseThrow();
			this.avisar("&e&l¡Derribad también " + a(otro.ficha) + "! &fSi no, se levanta", 100);
			return;
		}
		this.superadas = this.acto;
		this.gana = this.finalDoble();
		for (Jefe o : this.jefes) {
			o.cuerpo.mirar(null);
			if (o.hace != Hace.CAIDO) {
				o.cuerpo.gesto("muere", 1);
			}
			this.yacen.put(o, this.t);
		}
		this.jefes.clear();
		this.dispersar();
		if (this.gana) {
			return;
		}
		this.decir(q.ficha, q.ficha.cae);
		for (int i = 1; i < 4; i++) {
			this.rejas.get(i).abierta = false;
		}
		this.volver();
		this.vivos().forEach(p -> p.j.heal(10));
		this.avisar("&a&l¡" + q.ficha.mayuscula() + " ha caído! &fRecuperas salud", PAUSA);
		this.suena(SoundEvents.PLAYER_LEVELUP, 1);
		this.pasar(Etapa.PAUSA);
	}

	/** «al Alcaide», «a la Saetera». */
	private static String a(Ficha f) {
		return f.nombre.startsWith("el ") ? "al " + f.nombre.substring(3) : "a " + f.nombre;
	}

	/** Sin su jefe, la tropa se va. */
	private void dispersar() {
		this.cola.clear();
		for (Mob m : this.tropa) {
			this.polvo(ParticleTypes.POOF, m.position().add(0, 1, 0), 14, 0.3, 0.6, 0.05);
			m.discard();
		}
		this.tropa.clear();
		this.ondas.clear();
		this.lluvias.forEach(l -> l.flechas.forEach(Entity::discard));
		this.lluvias.clear();
	}

	// --- Herramientas -------------------------------------------------------------------------------------

	private static Vec3 pies(Jefe q) {
		return new Vec3(q.cuerpo.x(), q.cuerpo.y(), q.cuerpo.z());
	}

	/** Un punto de la figura, en bloques desde sus pies. @param lado hacia su izquierda */
	private static Vec3 desde(Jefe q, double lado, double alto, double frente) {
		double a = Math.toRadians(q.giro), c = Math.cos(a), s = Math.sin(a);
		return pies(q).add(c * lado - s * frente, alto, s * lado + c * frente);
	}

	private static double hasta(Jefe q, Jugador p) {
		return Math.hypot(p.j.getX() - q.cuerpo.x(), p.j.getZ() - q.cuerpo.z());
	}

	/** Si lo tiene delante. @param cuanto el coseno: 1, justo enfrente; 0, al lado */
	private static boolean delante(Jefe q, double x, double z, double cuanto) {
		double a = Math.toRadians(q.giro), dx = x - q.cuerpo.x(), dz = z - q.cuerpo.z(), d = Math.max(0.01, Math.hypot(dx, dz));
		return (-Math.sin(a) * dx + Math.cos(a) * dz) / d > cuanto;
	}

	private void elegir(Jefe q) {
		List<Jugador> l = this.vivos();
		q.objetivo = l.isEmpty() ? null : l.get(this.azar.nextInt(l.size()));
	}

	/** Gira hacia ese punto, sin pasarse de esos grados. */
	private static void mirar(Jefe q, double x, double z, float como) {
		q.giro = Mth.approachDegrees(q.giro, (float) Math.toDegrees(Math.atan2(-(x - q.cuerpo.x()), z - q.cuerpo.z())), como);
	}

	private static void mirar(Jefe q, float como) {
		mirar(q, q.objetivo.j.getX(), q.objetivo.j.getZ(), como);
	}

	private void llevar(Jefe q, double x, double z) {
		double r = Math.hypot(x - this.cx - 0.5, z - 0.5), k = r > RADIO ? RADIO / r : 1;
		q.cuerpo.llevar(this.cx + 0.5 + (x - this.cx - 0.5) * k, this.suelo + 1, 0.5 + (z - 0.5) * k, q.giro);
		this.aplastar(q.cuerpo.x(), q.cuerpo.z());
	}

	/** Avanza hacia donde mira. */
	private void avanzar(Jefe q, double cuanto) {
		double a = Math.toRadians(q.giro);
		this.llevar(q, q.cuerpo.x() - Math.sin(a) * cuanto, q.cuerpo.z() + Math.cos(a) * cuanto);
	}

	private static void quieto(Jefe q) {
		q.cuerpo.llevar(q.cuerpo.x(), q.cuerpo.y(), q.cuerpo.z(), q.giro);
	}

	/** Que los dos del final no se metan uno dentro de otro. */
	private void separar() {
		if (this.jefes.size() < 2 || this.jefes.stream().anyMatch(q -> q.hace == Hace.SALTO)) {
			return;
		}
		Jefe a = this.jefes.get(0), b = this.jefes.get(1);
		double dx = b.cuerpo.x() - a.cuerpo.x(), dz = b.cuerpo.z() - a.cuerpo.z(), d = Math.max(0.01, Math.hypot(dx, dz));
		if (d < 3.4) {
			for (Jefe q : this.jefes) {
				double s = (q == a ? -0.12 : 0.12) / d;
				if (q.hace != Hace.CAIDO) {
					this.llevar(q, q.cuerpo.x() + dx * s, q.cuerpo.z() + dz * s);
				}
			}
		}
	}

	private void herir(Jefe q, Jugador p, double x, double z, float dano, double fuerza) {
		this.herir(p, q.cuerpo.autor(), x, z, dano * (0.7F + 0.1F * this.acto), fuerza);
	}

	private void reventar(Jefe q, double x, double z, double radio, float dano, double fuerza) {
		for (Jugador p : this.vivos()) {
			double d = Math.hypot(p.j.getX() - x, p.j.getZ() - z);
			if (d < radio) {
				this.herir(q, p, x, z, d < radio * 0.6 ? dano : dano * 0.6F, fuerza);
			}
		}
	}

	private void sonido(Jefe q, SoundEvent cual, float fuerza, float tono) {
		this.sonido(q.cuerpo.x(), q.cuerpo.z(), cual, fuerza, tono);
	}

	// --- Lo que hacen -------------------------------------------------------------------------------------

	private void pasar(Jefe q, Hace a, int cuanto) {
		q.hace = a;
		q.desde = this.t;
		q.dura = cuanto;
		q.golpeados.clear();
		Esbirro c = q.cuerpo;
		switch (a) {
			case ANDA -> c.gesto(null, 1);
			case MAZA -> c.golpe("maza", cuanto);
			case CLAVADO -> c.gesto("clavado", 1);
			case ABRE -> c.golpe("abre", cuanto);
			case GIRA -> c.gesto("gira", 1);
			case MAREO -> c.gesto("mareo", 1);
			case CUBRE -> c.gesto("cubre", 1);
			case APUNTA -> c.golpe("apunta", cuanto);
			case LLUVIA -> c.golpe("lluvia", cuanto);
			case RAFAGA -> c.golpe("apunta", RAFAGA);
			case TAJO -> c.golpe("tajo", cuanto);
			case SALTO -> c.golpe("salta", cuanto);
			case CAIDO -> c.gesto("muere", 1);
			case POSA -> {
				// Acaba lo que estuviera haciendo.
			}
		}
	}

	/** Un gesto entero, sin moverse de donde está. */
	private void parar(Jefe q, String gesto) {
		this.pasar(q, Hace.POSA, q.cuerpo.dura(gesto));
		q.cuerpo.gesto(gesto, 1);
	}

	private void seguir(Jefe q) {
		this.elegir(q);
		this.pasar(q, Hace.ANDA, (q.furioso() ? 22 : 38) + this.azar.nextInt(20));
	}

	private void actuar(Jefe q) {
		int va = this.t - q.desde;
		if (q.hace == Hace.CAIDO) {
			this.yacer(q, va);
			return;
		}
		if (q.objetivo == null || !q.objetivo.vivo) {
			this.elegir(q);
			if (q.objetivo == null) {
				return;
			}
		}
		q.cuerpo.mirar(q.objetivo.j);
		switch (q.hace) {
			case ANDA -> this.andar(q, va);
			case MAZA -> this.maza(q, va);
			case ABRE -> this.abrir(q, va);
			case GIRA -> this.girar(q, va);
			case CUBRE -> this.cubrirse(q, va);
			case APUNTA -> this.apuntar(q, va);
			case LLUVIA -> this.pedirLluvia(q, va);
			case RAFAGA -> this.rafaga(q, va);
			case TAJO -> this.tajo(q, va);
			case SALTO -> this.saltar(q, va);
			default -> {
				quieto(q);
				if (this.t == q.ruge) {
					this.rugir(q);
				}
				if (q.abierto() && va % 8 == 0) {
					this.polvo(ParticleTypes.CRIT, pies(q).add(0, 5, 0), 10, 0.9, 0.2, 0.15);
				}
				if (va >= q.dura) {
					this.seguir(q);
				}
			}
		}
	}

	/** En el suelo, a la espera de que caiga el otro. */
	private void yacer(Jefe q, int va) {
		quieto(q);
		if (va % 5 == 0) {
			this.circulo(ParticleTypes.ENCHANT, q.cuerpo.x(), q.cuerpo.z(), 2.6, 14);
		}
		if (va < q.dura) {
			return;
		}
		q.vida = q.total * SE_LEVANTA;
		this.avisar("&c&l¡" + q.ficha.mayuscula() + " se levanta! &fTienen que caer casi a la vez", 80);
		this.sonido(q, SoundEvents.TOTEM_USE, 1.2F, 0.7F);
		this.parar(q, "levanta");
	}

	private void andar(Jefe q, int va) {
		mirar(q, q.es(Quien.VERDUGO) ? 16 : 10);
		double d = hasta(q, q.objetivo);
		if (q.es(Quien.SAETERA)) {
			this.rondar(q, d, va);
		} else {
			double v = d < 3 ? 0 : q.es(Quien.VERDUGO) ? 0.21 : 0.12;
			this.avanzar(q, q.furioso() ? v * 1.2 : v);
			if (v > 0 && va % (q.es(Quien.VERDUGO) ? 7 : 10) == 0) {
				this.pisar(q, 0.8F, q.es(Quien.VERDUGO) ? 1.2F : 0.7F);
			}
		}
		if (q.hace == Hace.ANDA && va >= q.dura) {
			this.atacar(q);
		}
	}

	/** Ni cerca ni lejos: rodea a quien persigue y, si se le echan encima, salta al otro lado. */
	private void rondar(Jefe q, double d, int va) {
		Jugador cerca = this.vivos().stream().min(Comparator.comparingDouble(p -> hasta(q, p))).orElse(q.objetivo);
		if (hasta(q, cerca) < 3.4 && this.t >= q.salta) {
			q.salta = this.t + (q.furioso() ? 110 : 150);
			for (Jugador p : this.vivos()) {
				if (hasta(q, p) < 4.5) {
					empujar(p, p.j.getX() - q.cuerpo.x(), p.j.getZ() - q.cuerpo.z(), 0.9, 0.35);
				}
			}
			this.polvo(ParticleTypes.CLOUD, pies(q), 24, 1.2, 0.2, 0.06);
			this.sonido(q, SoundEvents.ENDER_DRAGON_FLAP, 1.4F, 1.3F);
			double dx = this.cx + 0.5 - cerca.j.getX(), dz = 0.5 - cerca.j.getZ(), l = Math.hypot(dx, dz), a = l < 1 ? this.azar.nextDouble() * 6.28 : Math.atan2(dz, dx) + (this.azar.nextDouble() - 0.5);
			this.caeraEn(q, this.cx + 0.5 + Math.cos(a) * 15, 0.5 + Math.sin(a) * 15);
			this.pasar(q, Hace.SALTO, 18);
			return;
		}
		double a = Math.toRadians(q.giro), lado = q.veces % 2 == 0 ? 1 : -1, cerco = d < 8 ? -0.17 : d > 13 ? 0.17 : 0;
		double x = q.cuerpo.x() - Math.sin(a) * cerco + Math.cos(a) * 0.1 * lado, z = q.cuerpo.z() + Math.cos(a) * cerco + Math.sin(a) * 0.1 * lado;
		this.llevar(q, x, z);
		if (va % 9 == 0) {
			this.pisar(q, 1, 0.8F);
		}
	}

	private void atacar(Jefe q) {
		List<Hace> l = new ArrayList<>(switch (q.cuerpo.quien()) {
			case ALCAIDE -> List.of(Hace.MAZA, Hace.ABRE, Hace.CUBRE);
			case SAETERA -> List.of(Hace.APUNTA, Hace.LLUVIA, Hace.RAFAGA);
			case VERDUGO -> List.of(Hace.TAJO, Hace.ABRE, Hace.SALTO);
		});
		l.remove(q.antes);
		if (q.es(Quien.VERDUGO) && q.antes != Hace.TAJO && hasta(q, q.objetivo) < 5) {
			l.add(Hace.TAJO); // De cerca, casi siempre da un tajo.
		}
		Hace h = l.get(this.azar.nextInt(l.size()));
		q.antes = h;
		q.veces = q.es(Quien.SAETERA) ? this.azar.nextInt(2) : 0;
		switch (h) {
			case MAZA -> {
				this.avisar("&c&l¡Va a golpear el suelo! &fSal del círculo y salta la onda", 50);
				this.sonido(q, SoundEvents.CHAIN_PLACE, 2, 0.5F);
				this.pasar(q, h, 30);
			}
			case ABRE -> {
				this.avisar("&6&l¡Va a girar! &fAléjate: después se marea", 40);
				this.sonido(q, SoundEvents.RAVAGER_ROAR, 1.4F, 1.2F);
				this.pasar(q, h, 24);
			}
			case CUBRE -> {
				this.avisar("&9&l¡Se cubre con la puerta! &fAtácalo por la espalda", 60);
				this.sonido(q, SoundEvents.SHIELD_BLOCK.value(), 1.6F, 0.6F);
				this.pasar(q, h, 90);
			}
			case APUNTA -> {
				this.avisar("&c&l¡Apunta! &fSal de la línea roja", 36);
				this.sonido(q, SoundEvents.CROSSBOW_LOADING_START.value(), 2, 0.6F);
				this.pasar(q, h, 32);
			}
			case LLUVIA -> {
				this.avisar("&d&l¡Lluvia de flechas! &fSal de los círculos rojos", 60);
				this.sonido(q, SoundEvents.CROSSBOW_LOADING_START.value(), 2, 0.9F);
				this.pasar(q, h, 22);
			}
			case RAFAGA -> {
				this.avisar("&e&l¡Ráfaga! &fCúbrete con el escudo", 50);
				this.sonido(q, SoundEvents.CROSSBOW_LOADING_START.value(), 2, 1.2F);
				this.pasar(q, h, 18 + 5 * (q.furioso() ? 9 : 7));
			}
			case TAJO -> {
				this.sonido(q, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.5F);
				this.pasar(q, h, 18);
			}
			default -> {
				Jugador lejos = this.vivos().stream().max(Comparator.comparingDouble(p -> hasta(q, p))).orElse(q.objetivo);
				q.objetivo = lejos;
				this.avisar("&c&l¡Va a saltar! &fSal del círculo rojo", 40);
				this.sonido(q, SoundEvents.RAVAGER_ROAR, 1.4F, 1.5F);
				this.caeraEn(q, lejos.j.getX(), lejos.j.getZ());
				this.pasar(q, Hace.SALTO, 36);
			}
		}
	}

	// --- El Alcaide ---------------------------------------------------------------------------------------

	private void maza(Jefe q, int va) {
		mirar(q, va < q.dura - 8 ? 12 : 0);
		quieto(q);
		double a = Math.toRadians(q.giro), x = q.cuerpo.x() - Math.sin(a) * 2.6, z = q.cuerpo.z() + Math.cos(a) * 2.6;
		if (va % 4 == 0) {
			this.circulo(ROJO, x, z, MAZA, 24);
		}
		if (va < q.dura) {
			return;
		}
		this.reventar(q, x, z, MAZA, 10, 0.9);
		this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()), new Vec3(x, this.suelo + 1.2, z), 70, 1.6, 0.3, 0.3);
		this.polvo(ParticleTypes.EXPLOSION, new Vec3(x, this.suelo + 1.5, z), 4, 1, 0.3, 0);
		this.sonido(q, SoundEvents.ANVIL_LAND, 1.4F, 0.5F);
		this.sonido(q, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.7F);
		this.ondas.add(new Onda(q, x, z, this.t, new HashSet<>()));
		if (q.furioso() && q.veces++ == 0) {
			this.elegir(q);
			this.pasar(q, Hace.MAZA, 24);
			return;
		}
		this.avisar("&a&l¡Se le ha clavado la bola! &fAtácalo ahora: el doble de daño", 60);
		this.pasar(q, Hace.CLAVADO, 60);
	}

	/** @return si ya ha llegado al final */
	private boolean correr(Onda o) {
		double r = MAZA + (this.t - o.nace) * 0.42;
		int n = (int) (r * 5);
		for (int i = 0; i < n; i++) {
			double a = Math.PI * 2 * i / n, x = o.x + Math.cos(a) * r, z = o.z + Math.sin(a) * r;
			if (Math.hypot(x - this.cx, z) < 24) {
				this.polvo(i % 2 == 0 ? ROJO : new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()), new Vec3(x, this.suelo + 1.2, z), 1, 0, 0.1, 0.02);
			}
		}
		for (Jugador p : this.vivos()) {
			if (Math.abs(Math.hypot(p.j.getX() - o.x, p.j.getZ() - o.z) - r) < 0.6 && p.j.getY() < this.suelo + 1.3 && o.dados.add(p)) {
				this.herir(o.de, p, o.x, o.z, 5, 0.5);
			}
		}
		return r > 15;
	}

	private void abrir(Jefe q, int va) {
		mirar(q, 10);
		quieto(q);
		if (va % 4 == 0) {
			this.circulo(ROJO, q.cuerpo.x(), q.cuerpo.z(), BARRIDO, 26);
		}
		if (va >= q.dura) {
			this.pasar(q, Hace.GIRA, q.es(Quien.VERDUGO) ? 60 : 50);
		}
	}

	/** Lo hacen dos: el Alcaide, con la bola, y el Verdugo, con el hacha y corriendo. */
	private void girar(Jefe q, int va) {
		double dx = q.objetivo.j.getX() - q.cuerpo.x(), dz = q.objetivo.j.getZ() - q.cuerpo.z(), d = Math.max(0.5, Math.hypot(dx, dz)), v = q.es(Quien.VERDUGO) ? 0.24 : 0.15;
		q.giro -= 34;
		this.llevar(q, q.cuerpo.x() + dx / d * v, q.cuerpo.z() + dz / d * v);
		if (va % 5 == 0) {
			this.sonido(q, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, q.es(Quien.VERDUGO) ? 0.8F : 0.5F);
			this.polvo(ParticleTypes.SWEEP_ATTACK, pies(q).add(0, 2, 0), 3, 2, 0.4, 0);
		}
		for (Jugador p : this.vivos()) {
			if (hasta(q, p) < BARRIDO && this.t - q.golpeados.getOrDefault(p, -100) > 12) {
				q.golpeados.put(p, this.t);
				this.herir(q, p, q.cuerpo.x(), q.cuerpo.z(), 6, 1);
			}
		}
		if (va >= q.dura) {
			this.avisar("&a&l¡" + q.ficha.mayuscula() + " se ha mareado! &fAtaca ahora: el doble de daño", 60);
			this.pasar(q, Hace.MAREO, q.furioso() ? 50 : 65);
		}
	}

	private void cubrirse(Jefe q, int va) {
		mirar(q, 4);
		this.avanzar(q, hasta(q, q.objetivo) < 2.4 ? 0 : 0.08);
		if (va % 10 == 0) {
			this.pisar(q, 0.8F, 0.6F);
		}
		if (va == q.dura - q.cuerpo.hasta("portazo")) {
			q.cuerpo.gesto("portazo", 1);
		}
		if (va < q.dura) {
			return;
		}
		// Termina con un portazo.
		for (Jugador p : this.vivos()) {
			if (hasta(q, p) < 3.6 && delante(q, p.j.getX(), p.j.getZ(), 0.3)) {
				this.herir(q, p, q.cuerpo.x(), q.cuerpo.z(), 5, 1.4);
			}
		}
		this.sonido(q, SoundEvents.IRON_DOOR_CLOSE, 2, 0.6F);
		this.pasar(q, Hace.POSA, 9);
	}

	// --- La Saetera ---------------------------------------------------------------------------------------

	private void apuntar(Jefe q, int va) {
		mirar(q, va < q.dura - 9 ? 16 : 0);
		quieto(q);
		double a = Math.toRadians(q.giro);
		q.vx = -Math.sin(a);
		q.vz = Math.cos(a);
		boolean sale = va >= q.dura;
		if (va % 4 == 0 || sale) {
			for (double k = sale ? 3 : 2; k < 44; k += sale ? 0.5 : 2) {
				double x = q.cuerpo.x() + q.vx * k, z = q.cuerpo.z() + q.vz * k;
				if (Math.hypot(x - this.cx, z) < RADIO + 3) {
					// La estela sale del arco y baja hasta la línea roja.
					double arco = Math.max(0, 1 - (k - 3) / 7);
					this.polvo(sale ? ParticleTypes.CRIT : ROJO, sale ? desde(q, ARCO.x * arco, Mth.lerp(arco, 1.2, ARCO.y), k) : new Vec3(x, this.suelo + 1.2, z), 2, 0.1, 0.02, 0);
				}
			}
		}
		if (!sale) {
			return;
		}
		this.sonido(q, SoundEvents.CROSSBOW_SHOOT, 2, 0.5F);
		this.sonido(q, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.8F, 1.6F);
		for (Jugador p : this.vivos()) {
			double dx = p.j.getX() - q.cuerpo.x(), dz = p.j.getZ() - q.cuerpo.z();
			if (dx * q.vx + dz * q.vz > 0 && Math.abs(dx * q.vz - dz * q.vx) < 0.9) {
				this.herir(q, p, p.j.getX() - q.vx, p.j.getZ() - q.vz, 9, 1.1);
			}
		}
		if (q.veces++ < (q.furioso() ? 3 : 2)) {
			this.elegir(q);
			this.pasar(q, Hace.APUNTA, 22);
		} else {
			this.pasar(q, Hace.POSA, 20);
		}
	}

	private Arrow flecha(Jefe q, Vec3 de, Vec3 va, boolean cae) {
		Arrow f = new Arrow(EntityTypes.ARROW, this.nivel);
		f.setOwner(q.cuerpo.autor());
		f.pickup = AbstractArrow.Pickup.DISALLOWED;
		f.setNoGravity(cae);
		f.setPos(de);
		f.setBaseDamage(2.2);
		f.shoot(va.x, va.y, va.z, cae ? 0.7F : 1.9F, cae ? 0 : 3);
		this.nivel.addFreshEntity(f);
		return f;
	}

	private void pedirLluvia(Jefe q, int va) {
		mirar(q, 8);
		quieto(q);
		if (va == q.dura) {
			this.sonido(q, SoundEvents.CROSSBOW_SHOOT, 2, 1.3F);
			List<Jugador> l = new ArrayList<>(this.vivos());
			Collections.shuffle(l);
			int n = Math.min(14, 4 + l.size() / 2 + (q.furioso() ? 3 : 0));
			for (int i = 0; i < n; i++) {
				// Una a cada jugador; las que sobran, al azar.
				double a = this.azar.nextDouble() * Math.PI * 2, r = Math.sqrt(this.azar.nextDouble()) * (RADIO - 1);
				this.lluvias.add(new Lluvia(q, i < l.size() ? l.get(i).j.getX() : this.cx + Math.cos(a) * r, i < l.size() ? l.get(i).j.getZ() : Math.sin(a) * r, this.t + i * 3, new ArrayList<>()));
			}
		}
		if (va >= q.dura + 20) {
			this.seguir(q);
		}
	}

	/** @return si ya ha caído */
	private boolean llover(Lluvia l) {
		int va = this.t - l.nace;
		if (va < 0) {
			return false;
		}
		if (va % 5 == 0) {
			this.circulo(ROJO, l.x, l.z, FLECHA, 16);
		}
		if (va == 8) {
			for (int i = 0; i < 6; i++) {
				double a = i * 1.05, r = i == 0 ? 0 : 1.7;
				l.flechas.add(this.flecha(l.de, new Vec3(l.x + Math.cos(a) * r, this.suelo + 20, l.z + Math.sin(a) * r), new Vec3(0, -1, 0), true));
			}
		}
		if (va < 31) {
			return false;
		}
		l.flechas.forEach(Entity::discard);
		this.reventar(l.de, l.x, l.z, FLECHA, 6, 0.4);
		this.polvo(ParticleTypes.CRIT, new Vec3(l.x, this.suelo + 1.4, l.z), 30, 1, 0.2, 0.2);
		this.nivel.playSound(null, l.x, this.suelo + 1, l.z, SoundEvents.ARROW_HIT, SoundSource.HOSTILE, 1, 0.8F);
		return true;
	}

	private void rafaga(Jefe q, int va) {
		mirar(q, 9);
		quieto(q);
		if (va == RAFAGA) {
			q.cuerpo.gesto("rafaga", 1);
		}
		if (va >= RAFAGA && va % 5 == 0) {
			Vec3 de = desde(q, ARCO.x, ARCO.y, ARCO.z), alli = desde(q, 0, 0, Math.max(ARCO.z + 0.5, hasta(q, q.objetivo))).subtract(de);
			this.flecha(q, de, new Vec3(alli.x, q.objetivo.j.getY() + 1 + alli.horizontalDistanceSqr() * 0.007 - de.y, alli.z), false);
			this.sonido(q, SoundEvents.CROSSBOW_SHOOT, 1.4F, 1.1F);
		}
		if (va >= q.dura) {
			this.avisar("&a&l¡Sin flechas! &fAtácala mientras recarga: el doble de daño", 60);
			this.pasar(q, Hace.MAREO, q.furioso() ? 55 : 70);
		}
	}

	// --- El Verdugo ---------------------------------------------------------------------------------------

	private void tajo(Jefe q, int va) {
		if (va < q.dura) {
			mirar(q, va < q.dura - 6 ? 14 : 0);
			this.avanzar(q, hasta(q, q.objetivo) < 3 ? 0 : 0.12);
			if (va % 3 == 0) {
				double c = Math.toRadians(q.giro + 90);
				for (int i = -8; i <= 8; i++) {
					double b = c + i * 0.17;
					this.polvo(ROJO, new Vec3(q.cuerpo.x() + Math.cos(b) * TAJO, this.suelo + 1.2, q.cuerpo.z() + Math.sin(b) * TAJO), 1, 0, 0, 0);
				}
			}
			return;
		}
		if (va == q.dura) {
			this.sonido(q, SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.7F);
			double a = Math.toRadians(q.giro);
			this.polvo(ParticleTypes.SWEEP_ATTACK, pies(q).add(-Math.sin(a) * 2.6, 2, Math.cos(a) * 2.6), 6, 1.4, 0.3, 0);
			for (Jugador p : this.vivos()) {
				if (hasta(q, p) < TAJO && delante(q, p.j.getX(), p.j.getZ(), 0.1)) {
					this.herir(q, p, q.cuerpo.x(), q.cuerpo.z(), 8, 0.9);
				}
			}
		}
		if (va < q.dura + 12) {
			quieto(q);
		} else if (q.veces++ < (q.furioso() ? 2 : 1)) {
			this.pasar(q, Hace.TAJO, 14);
		} else {
			this.pasar(q, Hace.POSA, 24);
		}
	}

	private void caeraEn(Jefe q, double x, double z) {
		double r = Math.hypot(x - this.cx - 0.5, z - 0.5), k = r > RADIO - 1 ? (RADIO - 1) / r : 1;
		q.vx = q.cuerpo.x();
		q.vz = q.cuerpo.z();
		q.dx = this.cx + 0.5 + (x - this.cx - 0.5) * k;
		q.dz = 0.5 + (z - 0.5) * k;
	}

	/** El Verdugo cae con el hacha por delante; la Saetera solo se aparta. */
	private void saltar(Jefe q, int va) {
		boolean ataca = q.es(Quien.VERDUGO);
		int coge = ataca ? 20 : 0;
		if (ataca) {
			mirar(q, q.dx, q.dz, 20);
			if (va % 4 == 0) {
				this.circulo(ROJO, q.dx, q.dz, SALTO, 24);
			}
		}
		if (va < coge) {
			quieto(q);
			return;
		}
		double k = Mth.clamp((double) (va - coge) / (q.dura - coge), 0, 1);
		q.cuerpo.llevar(Mth.lerp(k, q.vx, q.dx), this.suelo + 1 + (ataca ? 5 : 3) * 4 * k * (1 - k), Mth.lerp(k, q.vz, q.dz), q.giro);
		if (k < 1) {
			return;
		}
		this.aplastar(q.dx, q.dz);
		if (!ataca) {
			this.sonido(q, SoundEvents.SKELETON_STEP, 1.6F, 0.6F);
			this.pasar(q, Hace.POSA, 8);
			return;
		}
		this.reventar(q, q.dx, q.dz, SALTO, 11, 1);
		this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()), pies(q), 70, 1.6, 0.3, 0.3);
		this.polvo(ParticleTypes.EXPLOSION, pies(q).add(0, 0.5, 0), 4, 1, 0.3, 0);
		this.sonido(q, SoundEvents.ANVIL_LAND, 1.4F, 0.6F);
		if (q.furioso() && q.veces++ == 0) {
			Jugador lejos = this.vivos().stream().max(Comparator.comparingDouble(p -> hasta(q, p))).orElse(q.objetivo);
			this.caeraEn(q, lejos.j.getX(), lejos.j.getZ());
			this.pasar(q, Hace.SALTO, 36);
			return;
		}
		this.avisar("&a&l¡Se le ha clavado el hacha! &fAtácalo ahora: el doble de daño", 60);
		this.pasar(q, Hace.CLAVADO, 60);
	}

	// --- Daño ---------------------------------------------------------------------------------------------

	@Override
	boolean tocar(Jugador a, Entity e) {
		if (e.entityTags().contains(TROPA)) {
			return true;
		}
		Jefe q = this.jefe(e);
		if (q != null && this.t - a.golpea >= 8) {
			a.golpea = this.t;
			this.danar(a.j, q, q.abierto() ? 2 : 1);
		}
		return false;
	}

	@Override
	void flecha(ServerPlayer j, AABB caja, double cuanto) {
		this.jefes.stream().filter(q -> q.cuerpo.caja().equals(caja)).findFirst().ifPresent(q -> this.danar(j, q, cuanto));
	}

	@Override
	void tomate(ServerPlayer j, Entity e) {
		Jefe q = this.jefe(e);
		if (q != null) {
			this.danar(j, q, 0.5);
		}
	}

	private void danar(ServerPlayer j, Jefe q, double cuanto) {
		if (q.vida <= 0 || this.etapa != Etapa.PELEA) {
			return;
		}
		if (q.hace == Hace.CUBRE) {
			if (delante(q, j.getX(), j.getZ(), -0.1)) {
				Juegos.sonar(j, SoundEvents.SHIELD_BLOCK.value(), 0.7F, 0.8F);
				return;
			}
			cuanto *= 2;
		}
		q.vida -= cuanto;
		q.cuerpo.encajar();
		this.polvo(cuanto > 1 ? ParticleTypes.CRIT : ParticleTypes.DAMAGE_INDICATOR, pies(q).add(0, 2.4, 0), cuanto > 1 ? 10 : 2, 0.9, 0.8, 0.2);
		this.nivel.playSound(null, j.blockPosition(), q.ficha.duele, SoundSource.HOSTILE, 0.8F, cuanto > 1 ? 0.8F : 0.6F);
		if (q.vida <= 0) {
			this.derribar(q);
		}
	}

	// --- Reglas -------------------------------------------------------------------------------------------

	@Override
	void golpe(Jugador a, Jugador v) {
	}

	@Override
	String frase(Jugador p) {
		return this.elegir(p, FRASES, new String[0]);
	}

	@Override
	String linea(Jugador p) {
		return p.vivo || !p.juega || this.finalDoble() ? super.linea(p) : "&fVuelves cuando caiga " + (this.jefes.isEmpty() ? "el siguiente jefe" : this.jefes.getFirst().ficha.nombre);
	}

	@Override
	String barra() {
		String queda = this.t > DURA - 60 * 20 ? " &7· &c" + Math.max(0, (DURA - this.t) / 20) + " s" : "";
		if (this.jefes.isEmpty()) {
			return (this.acto == 0 ? "&fLos esbirros" : this.acto < 3 ? "&fSe acerca otro jefe" : "&fSe oyen pasos detrás del portón") + queda;
		}
		if (!this.finalDoble()) {
			Ficha f = this.jefes.getFirst().ficha;
			return f.color + f.mayuscula() + " &7· &f" + this.acto + " de 3" + queda;
		}
		return this.jefes.stream().map(q -> q.hace == Hace.CAIDO ? "&7" + q.ficha.mayuscula() + " &fse levanta en &e" + Math.max(0, (q.desde + q.dura - this.t + 19) / 20) + " s" : q.ficha.color + q.ficha.mayuscula()).collect(Collectors.joining(" &7· ")) + queda;
	}

	@Override
	float queda() {
		if (this.jefes.isEmpty()) {
			return 1;
		}
		double parte = this.finalDoble() ? VUELVEN : 1;
		return (float) Mth.clamp(this.jefes.stream().mapToDouble(q -> q.vida / (q.total * parte)).average().orElse(1), 0, 1);
	}

	@Override
	boolean acabada() {
		return this.t > 1 && (this.gana || this.vivos().isEmpty() || this.t >= DURA);
	}

	@Override
	void rematar() {
		if (this.gana) {
			this.dispersar();
			this.decir(Ficha.de(this.orden.get(2)), "Vale, vale, nos rendimos. A ver quién se lo cuenta al rey.");
			for (Jefe q : this.yacen.keySet()) {
				this.polvo(ParticleTypes.TOTEM_OF_UNDYING, pies(q).add(0, 3, 0), 120, 1, 1.5, 0.7);
			}
			this.yacen.replaceAll((q, x) -> this.t + 200); // Hasta que se cierre la partida.
			this.suena(SoundEvents.RAVAGER_DEATH, 0.6F);
			return;
		}
		this.cola.clear();
		this.tropa.forEach(m -> m.setTarget(null));
		if (!this.jefes.isEmpty()) {
			this.jefes.forEach(q -> q.cuerpo.gesto("burla", 1));
			this.decir(this.jefes.getFirst().ficha, "¿Ya está? Pues hala, a barrer el patio.");
		}
		this.suena(SoundEvents.PILLAGER_CELEBRATE, 0.7F);
	}

	@Override
	void despues() {
		this.mover();
	}

	@Override
	void recoger() {
		this.jefes.forEach(q -> q.cuerpo.quitar());
		this.yacen.keySet().forEach(q -> q.cuerpo.quitar());
		this.jefes.clear();
		this.yacen.clear();
		this.dispersar();
		if (this.t > 0) {
			this.limpiar();
		}
	}
}
