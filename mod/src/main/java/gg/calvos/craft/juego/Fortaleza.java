package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.ReyCreeper;
import gg.calvos.craft.ciudad.ReyCreeper.Gesto;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * El Rey Creeper: todos contra su ejército, en el patio de su fortaleza. Cinco oleadas de criaturas y, después, el rey, que sigue pidiendo refuerzos.
 * Todo crece con cada oleada y con los que juegan. Aquí se pierde salud de verdad; quien cae vuelve cuando los demás acaban la oleada.
 */
public final class Fortaleza extends Patio {
	private static final int DURA = 14 * 60 * 20, OLEADAS = 5;
	/** Lo que se espera a que acaben con una oleada antes de mandar la siguiente. */
	private static final int AGUANTA = 75 * 20;
	/** Salud del rey: una parte fija y otra por cada jugador. */
	private static final int AGUANTE = 60, POR_JUGADOR = 45;
	private static final double EXPLOSION = 6.5, CARTUCHO = 2.8;
	private static final double[] FASES = {0.66, 0.33};
	private static final String[] FRASES = {
		"%s ha caído con honor. Con poco, pero con honor.", "%s se ha llevado una paliza de la hostia.", "A %s le han dejado el culo como un bebedero de patos.",
		"%s dijo «yo voy delante». Y fue.", "%s descansa en la muralla. Y en trocitos.", "%s ha parado el golpe con los dientes."
	};
	private static final String[] AVISAN = {"&fZombis por las puertas", "&fHay arqueros: usa el escudo", "&fArañas: saltan desde lejos", "&fNo dejes que se te peguen", "&fLa guardia real"};
	private static final String[] PROVOCA = {
		"¿Venís a mi casa sin invitación? Soltad a los muertos.", "¿Y los arqueros? ¡Que alguien despierte a los putos arqueros!", "Bonito escudo. A ver si aguanta ocho patas.",
		"Mis primos no saben abrazar despacio.", "Se acabó la broma. ¡Guardia real, traedme sus cojones en una bandeja!"
	};

	/** Lo que trae cada oleada, repetido según lo a menudo que sale. */
	private static final List<List<Clase>> MEZCLA = List.of(
		List.of(Clase.ZOMBI),
		List.of(Clase.ZOMBI, Clase.ZOMBI, Clase.ZOMBI, Clase.ESQUELETO, Clase.ESQUELETO),
		List.of(Clase.ZOMBI, Clase.ZOMBI, Clase.ESQUELETO, Clase.ARANA, Clase.ARANA),
		List.of(Clase.MOMIA, Clase.MOMIA, Clase.ESQUELETO, Clase.ARANA, Clase.CREEPER, Clase.CREEPER),
		List.of(Clase.GUARDIA, Clase.GUARDIA, Clase.VERDUGO, Clase.ESQUELETO, Clase.CREEPER)
	);
	private static final List<Clase> REFUERZOS = List.of(Clase.ZOMBI, Clase.MOMIA, Clase.ESQUELETO, Clase.ARANA), ESCOLTA = List.of(Clase.GUARDIA, Clase.VERDUGO);

	private enum Etapa {
		PAUSA, OLEADA, SALIDA, REY
	}

	private enum Hace {
		ANDA, HINCHA, APUNTA, EMBISTE, MAREO, BRILLO, POSA, DINAMITA, GUARDIA
	}

	/** Los que protegen al rey mientras no se le puede hacer daño. */
	private final Set<Mob> escolta = new HashSet<>();
	private final Set<Jugador> embestidos = new HashSet<>();
	private final List<Bomba> bombas = new ArrayList<>();
	private Etapa etapa = Etapa.PAUSA;
	/** Cuándo empezó la etapa. */
	private int entra;
	private int oleada, superadas, deLaOleada;
	private int refuerzo;

	private ReyCreeper jefe;
	private double vida, total;
	private Hace hace = Hace.ANDA;
	/** Lo último que hizo, para no repetirse. */
	private Hace antes = Hace.ANDA;
	/** Cuándo empezó y cuánto dura lo que hace. */
	private int desde, dura = 60;
	private int fase;
	private Jugador objetivo;
	private double vx, vz;
	private float giro;

	Fortaleza(ServerLevel nivel) {
		super(Tipo.CREEPER, nivel);
	}

	@Override
	boolean gana() {
		return this.total > 0 && this.vida <= 0;
	}

	/** Hasta cinco. */
	@Override
	int superadas() {
		return this.superadas;
	}

	@Override
	int porParte() {
		return 10;
	}

	@Override
	String balance(boolean gana, int n) {
		return gana ? "&fEl Rey Creeper ha caído. " : "&fEl Rey Creeper conserva la corona. "
			+ (this.superadas == 0 ? "" : (n == 1 ? "Has superado " : "Habéis superado ") + this.superadas + (this.superadas == 1 ? " oleada. " : " oleadas. "));
	}

	@Override
	int dureza() {
		return this.oleada;
	}

	@Override
	boolean esJefe(Entity e) {
		return this.jefe.es(e);
	}

	@Override
	void flecha(ServerPlayer j, AABB caja, double cuanto) {
		this.danar(j, cuanto);
	}

	@Override
	void menos(Mob m) {
		this.escolta.remove(m);
	}

	// --- Lo que se lleva ----------------------------------------------------------------------------------

	@Override
	ItemStack arma() {
		return util(Items.IRON_SWORD, "&fEspada", "&7Al Rey Creeper le duele el doble si está mareado");
	}

	@Override
	void preparar() {
		this.limpiar();
		this.ponerRejas();
		this.jefe = new ReyCreeper(this.nivel, this.cx, this.suelo + 1, -29);
	}

	private void decir(String que) {
		this.todos.forEach(p -> p.j.sendSystemMessage(Texto.de("&a&lRey Creeper&7: &f" + que)));
	}

	// --- Las oleadas --------------------------------------------------------------------------------------

	private void pasar(Etapa a) {
		this.etapa = a;
		this.entra = this.t;
	}

	@Override
	void tick() {
		if (this.t == 1) {
			this.son = Math.max(1, (int) this.jugaban());
			this.total = this.vida = AGUANTE + POR_JUGADOR * this.son;
			this.decir("Anda, si han venido a morirse a mi patio. Qué detalle.");
			this.pasar(Etapa.PAUSA);
		}
		int va = this.t - this.entra;
		switch (this.etapa) {
			case PAUSA -> {
				if (va >= PAUSA) {
					if (this.oleada < OLEADAS) {
						this.empezarOleada();
					} else {
						this.salir();
					}
				}
			}
			case OLEADA -> {
				if (va % 18 == 0) {
					this.soltar(1 + this.son / 7);
				}
				if (this.cola.isEmpty() && this.tropa.isEmpty() || va > AGUANTA) {
					this.acabarOleada();
				} else if (va > 20 * 20 && this.cola.isEmpty() && this.tropa.size() <= 3 && va % 20 == 0) {
					this.tropa.forEach(m -> m.setGlowingTag(true)); // Que no haya que buscar al último.
				}
			}
			case SALIDA -> this.entrar(va);
			case REY -> this.reinar(va);
		}
		this.mandar();
		this.cuidar();
		this.rejas.forEach(Reja::tick);
		this.bombas.removeIf(this::caer);
		this.jefe.tick();
	}

	private void empezarOleada() {
		this.oleada++;
		int w = this.oleada, n = 2 + w + (int) Math.round(this.son * (0.9 + 0.35 * w));
		List<Clase> l = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			l.add(i < MEZCLA.get(w - 1).size() ? MEZCLA.get(w - 1).get(i) : this.una(MEZCLA.get(w - 1)));
		}
		Collections.shuffle(l, new java.util.Random(this.azar.nextLong()));
		this.cola.addAll(l);
		if (w == OLEADAS) {
			for (int i = 0; i < 1 + this.son / 8; i++) {
				this.cola.addLast(Clase.CAPITAN);
			}
		}
		this.deLaOleada = this.cola.size() + this.tropa.size();
		// La primera, por los lados; desde la segunda, también por la espalda.
		this.rejas.get(1).abierta = this.rejas.get(3).abierta = true;
		this.rejas.get(2).abierta = w > 1;
		this.todos.forEach(p -> Juegos.titulo(p.j, "&e&lOleada " + w, AVISAN[w - 1], 5, 35, 10));
		this.suena(SoundEvents.RAID_HORN.value(), 1);
		this.decir(PROVOCA[w - 1]);
		this.pasar(Etapa.OLEADA);
	}

	private void acabarOleada() {
		this.superadas = this.oleada;
		boolean limpio = this.tropa.isEmpty();
		if (limpio) {
			for (int i = 1; i < 4; i++) {
				this.rejas.get(i).abierta = false;
			}
		}
		this.volver();
		this.vivos().forEach(p -> p.j.heal(8));
		this.avisar(this.oleada < OLEADAS ? "&a&l¡Oleada superada! &fRecuperas salud" : "&a&l¡Oleadas superadas! &fSe oyen pasos detrás del portón", PAUSA);
		this.suena(SoundEvents.PLAYER_LEVELUP, 1);
		this.pasar(Etapa.PAUSA);
	}

	// --- El rey -------------------------------------------------------------------------------------------

	private void salir() {
		this.rejas.getFirst().abierta = true;
		this.todos.forEach(p -> Juegos.titulo(p.j, "&a&lRey Creeper", "&fSe abre el portón", 5, 45, 10));
		this.suena(SoundEvents.ENDER_DRAGON_GROWL, 0.7F);
		this.decir("Ya bajo yo. Si quieres algo bien hecho, revienta tú mismo a la gente.");
		this.pasar(Etapa.SALIDA);
	}

	private void entrar(int va) {
		if (va < 30) {
			return;
		}
		this.giro = 0;
		this.jefe.llevar(this.cx, Math.min(-13, this.jefe.z() + 0.2), 0);
		if (va % 9 == 0) {
			this.sonido(SoundEvents.RAVAGER_STEP, 2, 0.5F);
			this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()), this.pies(), 20, 1.4, 0.1, 0.1);
		}
		if (this.jefe.z() >= -13) {
			this.rejas.getFirst().abierta = false;
			this.sonido(SoundEvents.RAVAGER_ROAR, 2, 0.6F);
			for (Jugador p : this.vivos()) {
				if (this.hasta(p) < 8) {
					empujar(p, p.j.getX() - this.jefe.x(), p.j.getZ() - this.jefe.z(), 1, 0.4);
				}
			}
			for (int i = 1; i < 4; i++) {
				this.rejas.get(i).abierta = true;
			}
			this.refuerzo = this.t + 15 * 20;
			this.pasar(Etapa.REY);
			this.pasar(Hace.ANDA, 40);
		}
	}

	/** Los refuerzos no paran mientras el rey siga en pie. */
	private void reforzar() {
		if (this.t % 18 == 0) {
			this.soltar(1 + this.son / 7);
		}
		if (this.t < this.refuerzo || this.hace == Hace.GUARDIA) {
			return;
		}
		this.refuerzo = this.t + (this.furioso() ? 17 : 22) * 20;
		int caben = 3 + (int) (this.son * 1.2) - this.tropa.size() - this.cola.size(), n = Math.min(caben, 1 + this.fase + (int) Math.round(this.son * 0.45));
		for (int i = 0; i < n; i++) {
			this.cola.add(this.una(this.furioso() && i % 3 == 0 ? ESCOLTA : REFUERZOS));
		}
		if (n > 0) {
			this.sonido(SoundEvents.RAID_HORN.value(), 1, 1.3F);
		}
	}

	private void pasar(Hace a, int cuanto) {
		this.hace = a;
		this.desde = this.t;
		this.dura = cuanto;
		this.jefe.gesto(a == Hace.HINCHA ? Gesto.HINCHA : a == Hace.MAREO ? Gesto.MAREO : a == Hace.EMBISTE ? Gesto.EMBISTE : Gesto.NADA);
	}

	private boolean furioso() {
		return this.fase == FASES.length;
	}

	private void reinar(int total) {
		this.reforzar();
		this.flechazos(this.jefe.caja());
		if (this.objetivo == null || !this.objetivo.vivo) {
			this.elegir();
		}
		if (this.objetivo == null) {
			return;
		}
		int va = this.t - this.desde;
		switch (this.hace) {
			case ANDA -> this.andar(va);
			case HINCHA -> this.hinchar(va);
			case APUNTA -> this.apuntar(va);
			case EMBISTE -> this.embestir(va);
			case MAREO -> {
				if (va % 8 == 0) {
					this.polvo(ParticleTypes.CRIT, this.cabeza().add(0, 1.4, 0), 10, 0.9, 0.2, 0.15);
				}
				if (va >= this.dura) {
					this.seguir();
				}
			}
			case BRILLO -> this.brillar(va);
			case POSA -> {
				if (va >= this.dura) {
					this.seguir();
				}
			}
			case DINAMITA -> this.lanzar(va);
			case GUARDIA -> this.guardarse(va);
		}
	}

	private Vec3 cabeza() {
		return new Vec3(this.jefe.x(), this.suelo + 5, this.jefe.z());
	}

	private Vec3 pies() {
		return new Vec3(this.jefe.x(), this.suelo + 1, this.jefe.z());
	}

	private double hasta(Jugador p) {
		return Math.hypot(p.j.getX() - this.jefe.x(), p.j.getZ() - this.jefe.z());
	}

	private void elegir() {
		List<Jugador> l = this.vivos();
		this.objetivo = l.isEmpty() ? null : l.get(this.azar.nextInt(l.size()));
	}

	/** Gira hacia ese punto, sin pasarse de esos grados. */
	private void mirar(double x, double z, float como) {
		float quiere = (float) Math.toDegrees(Math.atan2(-(x - this.jefe.x()), z - this.jefe.z()));
		this.giro = Mth.approachDegrees(this.giro, quiere, como);
	}

	private void llevar(double x, double z) {
		double r = Math.hypot(x - this.cx - 0.5, z - 0.5), k = r > RADIO ? RADIO / r : 1;
		this.jefe.llevar(this.cx + 0.5 + (x - this.cx - 0.5) * k, 0.5 + (z - 0.5) * k, this.giro);
		this.aplastar(this.jefe.x(), this.jefe.z());
	}

	private void quieto() {
		this.jefe.llevar(this.jefe.x(), this.jefe.z(), this.giro);
	}

	private void andar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 9);
		double d = this.hasta(this.objetivo), v = d < 2.4 ? 0 : this.furioso() ? 0.2 : 0.15, a = Math.toRadians(this.giro);
		this.llevar(this.jefe.x() - Math.sin(a) * v, this.jefe.z() + Math.cos(a) * v);
		if (v > 0 && va % 8 == 0) {
			this.sonido(SoundEvents.IRON_GOLEM_STEP, 0.9F, 0.7F);
		}
		// A quien se le pega demasiado lo aparta con la barriga.
		if (va % 14 == 0) {
			for (Jugador p : this.vivos()) {
				if (this.hasta(p) < 1.8) {
					this.herir(p, this.jefe.x(), this.jefe.z(), 3, 0.5);
				}
			}
		}
		if (va >= this.dura) {
			this.atacar();
		}
	}

	private void seguir() {
		this.elegir();
		this.pasar(Hace.ANDA, (this.furioso() ? 28 : 45) + this.azar.nextInt(25));
	}

	private void atacar() {
		List<Hace> l = new ArrayList<>(List.of(Hace.HINCHA, Hace.APUNTA, Hace.BRILLO, Hace.DINAMITA));
		l.remove(this.antes);
		Hace h = l.get(this.azar.nextInt(l.size()));
		this.antes = h;
		switch (h) {
			case HINCHA -> {
				this.avisar("&c&l¡Va a explotar! &fAléjate de él", 50);
				this.sonido(SoundEvents.CREEPER_PRIMED, 2, 0.5F);
				this.pasar(h, 50);
			}
			case APUNTA -> {
				this.elegir();
				this.avisar("&6&l¡Va a embestir! &fApártate: si se estampa, se marea", 30);
				this.sonido(SoundEvents.RAVAGER_ROAR, 1.6F, 1.2F);
				this.pasar(h, 28);
			}
			case BRILLO -> {
				this.avisar("&e&l¡La corona se ilumina! &fNo la mires", 40);
				this.suena(SoundEvents.BEACON_POWER_SELECT, 1.4F);
				this.pasar(h, 38);
			}
			default -> {
				this.avisar("&d&l¡Dinamita! &fSal de los círculos rojos", 40);
				this.pasar(h, 20);
			}
		}
	}

	private void hinchar(int va) {
		this.quieto();
		this.jefe.hincha((float) va / this.dura);
		if (va % 5 == 0) {
			this.circulo(ROJO, this.jefe.x(), this.jefe.z(), EXPLOSION, 36);
		}
		if (va < this.dura) {
			return;
		}
		this.jefe.hincha(0);
		this.reventar(this.pies(), EXPLOSION, 12, 1.1);
		this.polvo(ParticleTypes.EXPLOSION, this.pies().add(0, 1.5, 0), 14, 3, 1, 0);
		this.sonido(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.8F);
		this.pasar(Hace.POSA, 25);
	}

	private void apuntar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), va < this.dura - 8 ? 14 : 0);
		this.quieto();
		double a = Math.toRadians(this.giro);
		this.vx = -Math.sin(a);
		this.vz = Math.cos(a);
		if (va % 4 == 0) {
			for (int k = 2; k < 42; k += 2) {
				double x = this.jefe.x() + this.vx * k, z = this.jefe.z() + this.vz * k;
				if (Math.hypot(x - this.cx, z) < RADIO + 2.5) {
					this.polvo(ROJO, new Vec3(x, this.suelo + 1.2, z), 2, 0.15, 0.02, 0);
				}
			}
		}
		if (va >= this.dura) {
			this.embestidos.clear();
			this.pasar(Hace.EMBISTE, 60);
		}
	}

	private void embestir(int va) {
		double x = this.jefe.x() + this.vx * 0.85, z = this.jefe.z() + this.vz * 0.85;
		this.llevar(x, z);
		this.polvo(ParticleTypes.CLOUD, this.pies(), 3, 0.6, 0.1, 0.02);
		if (va % 4 == 0) {
			this.sonido(SoundEvents.RAVAGER_STEP, 1.4F, 0.9F);
		}
		for (Jugador p : this.vivos()) {
			if (this.hasta(p) < 2.3 && p.j.getY() < this.suelo + 5 && this.embestidos.add(p)) {
				this.herir(p, p.j.getX() - this.vx, p.j.getZ() - this.vz, 9, 1.3);
			}
		}
		if (Math.hypot(x - this.cx - 0.5, z - 0.5) >= RADIO || va >= this.dura) {
			this.sonido(SoundEvents.ANVIL_LAND, 1, 0.7F);
			this.polvo(ParticleTypes.EXPLOSION, this.cabeza(), 3, 0.8, 0.6, 0);
			this.avisar("&a&l¡Está mareado! &fAtácalo ahora: el doble de daño", 70);
			this.pasar(Hace.MAREO, this.furioso() ? 55 : 75);
		}
	}

	private void brillar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 5);
		this.quieto();
		this.polvo(ParticleTypes.END_ROD, this.cabeza().add(0, 1.6, 0), 3, 0.8, 0.3, 0.05);
		if (va < this.dura) {
			return;
		}
		this.polvo(ParticleTypes.FIREWORK, this.cabeza().add(0, 1.6, 0), 80, 0.4, 0.4, 0.4);
		this.suena(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.2F);
		int ciegos = 0;
		for (Jugador p : this.vivos()) {
			if (p.j.getLookAngle().dot(this.cabeza().subtract(p.j.getEyePosition()).normalize()) > 0.62) {
				p.j.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false));
				Juegos.titulo(p.j, "&f&l✦", "&eTe ha deslumbrado", 0, 25, 10);
				ciegos++;
			}
		}
		this.avisar(ciegos == 0 ? "&aNadie ha mirado. &fSe queda posando: aprovecha" : "&fSe queda posando: aprovecha", 45);
		this.pasar(Hace.POSA, 50);
	}

	private void lanzar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 6);
		this.quieto();
		if (va < this.dura) {
			return;
		}
		List<Jugador> l = new ArrayList<>(this.vivos());
		Collections.shuffle(l);
		int n = Math.min(12, 3 + l.size() / 3 + (this.furioso() ? 2 : 0));
		for (int i = 0; i < n; i++) {
			// Uno a cada jugador; los que sobran, al azar.
			double a = this.azar.nextDouble() * Math.PI * 2, r = Math.sqrt(this.azar.nextDouble()) * (RADIO - 1);
			double x = i < l.size() ? l.get(i).j.getX() : this.cx + Math.cos(a) * r, z = i < l.size() ? l.get(i).j.getZ() : Math.sin(a) * r;
			this.bombas.add(new Bomba(this.nivel, this.cabeza(), new Vec3(x, this.suelo + 1, z), this.t + i * 2));
		}
		this.sonido(SoundEvents.TNT_PRIMED, 1.6F, 0.8F);
		this.pasar(Hace.ANDA, 55);
	}

	/** Un cartucho por el aire. En las dos ediciones se ve como dinamita encendida. */
	private static final class Bomba extends PrimedTnt {
		private static final int VUELO = 34;
		private final Vec3 de, a;
		private final int sale;

		Bomba(ServerLevel nivel, Vec3 de, Vec3 a, int sale) {
			super(EntityTypes.TNT, nivel);
			this.de = de;
			this.a = a;
			this.sale = sale;
			this.setFuse(VUELO + 10);
			this.setNoGravity(true);
			this.setPos(de);
			nivel.addFreshEntity(this);
		}

		@Override
		public void tick() {
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** @return si ya ha explotado */
	private boolean caer(Bomba b) {
		double k = Mth.clamp((double) (this.t - b.sale) / Bomba.VUELO, 0, 1);
		Vec3 p = b.de.lerp(b.a, k);
		b.setPos(p.x, p.y + 5 * 4 * k * (1 - k), p.z);
		b.needsSync = true;
		if (this.t % 5 == 0) {
			this.circulo(ROJO, b.a.x, b.a.z, CARTUCHO, 16);
		}
		if (k < 1) {
			return false;
		}
		this.reventar(b.a, CARTUCHO, 6, 0.6);
		this.polvo(ParticleTypes.EXPLOSION, b.a.add(0, 0.6, 0), 2, 0.6, 0.2, 0);
		this.nivel.playSound(null, b.a.x, b.a.y, b.a.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8F, 1.4F);
		b.discard();
		return true;
	}

	// --- La guardia -----------------------------------------------------------------------------------------------

	private void siguienteFase() {
		this.fase++;
		this.decir(this.fase == 1 ? "¡Eso ha dolido, joder! ¡Guardias! ¿Para qué cojones os pago?" : "¡La corona no! ¡Todos aquí! ¡Que no quede ni uno vivo!");
		this.avisar("&e&l¡Llama a su guardia! &fAcabad con ella: él no recibe daño", 90);
		this.suena(SoundEvents.RAID_HORN.value(), 0.8F);
		this.jefe.hincha(0);
		int n = Math.min(24, 2 + (int) Math.round(this.son * 0.7));
		for (int i = 0; i < n; i++) {
			this.escolta.add(this.nacer(ESCOLTA.get(i % 2), 1 + i % 3));
		}
		if (this.furioso()) {
			this.escolta.add(this.nacer(Clase.CAPITAN, 2));
		}
		this.pasar(Hace.GUARDIA, 40 * 20);
	}

	/** Espera en el centro; mientras le quede guardia, no se le puede hacer daño. */
	private void guardarse(int va) {
		double dx = this.cx + 0.5 - this.jefe.x(), dz = 0.5 - this.jefe.z(), d = Math.hypot(dx, dz);
		if (d > 0.4) {
			this.mirar(this.cx + 0.5, 0.5, 20);
			this.llevar(this.jefe.x() + dx / d * Math.min(d, 0.35), this.jefe.z() + dz / d * Math.min(d, 0.35));
		} else {
			this.giro += 3;
			this.quieto();
		}
		if (va % 5 == 0) {
			for (int h = 0; h < 4; h++) {
				double a = this.t * 0.12 + h * Math.PI / 2;
				this.polvo(ParticleTypes.HAPPY_VILLAGER, new Vec3(this.jefe.x() + Math.cos(a) * 2.4, this.suelo + 1.4 + h * 1.2, this.jefe.z() + Math.sin(a) * 2.4), 2, 0.1, 0.1, 0);
			}
			this.circulo(ParticleTypes.ENCHANT, this.jefe.x(), this.jefe.z(), 2.6, 14);
		}
		if (this.escolta.isEmpty() || va >= this.dura) {
			this.escolta.clear();
			this.avisar("&a&l¡Sin guardia! &fEl rey vuelve a recibir daño", 60);
			this.sonido(SoundEvents.SHIELD_BREAK.value(), 1.6F, 0.7F);
			this.vivos().forEach(p -> p.j.heal(6));
			this.volver();
			this.seguir();
		}
	}

	// --- Daño -----------------------------------------------------------------------------------------------------

	private void sonido(SoundEvent cual, float fuerza, float tono) {
		this.sonido(this.jefe.x(), this.jefe.z(), cual, fuerza, tono);
	}

	private void reventar(Vec3 donde, double radio, float dano, double fuerza) {
		for (Jugador p : this.vivos()) {
			double d = Math.hypot(p.j.getX() - donde.x, p.j.getZ() - donde.z);
			if (d < radio) {
				this.herir(p, donde.x, donde.z, d < radio * 0.6 ? dano : dano * 0.6F, fuerza);
			}
		}
	}

	/** @param x desde dónde viene el golpe */
	private void herir(Jugador p, double x, double z, float dano, double fuerza) {
		this.herir(p, this.jefe.autor(), x, z, dano * (1 + 0.12F * this.fase), fuerza);
	}

	@Override
	boolean tocar(Jugador a, Entity e) {
		if (e.entityTags().contains(TROPA)) {
			return true;
		}
		if (this.jefe.es(e) && this.t - a.golpea >= 8) {
			a.golpea = this.t;
			this.danar(a.j, this.hace == Hace.MAREO || this.hace == Hace.POSA ? 2 : 1);
		}
		return false;
	}

	@Override
	void tomate(ServerPlayer j, Entity e) {
		if (this.jefe != null && this.jefe.es(e)) {
			this.danar(j, 0.5);
		}
	}

	private void danar(ServerPlayer j, double cuanto) {
		if (this.vida <= 0 || this.etapa != Etapa.REY) {
			return;
		}
		if (this.hace == Hace.GUARDIA) {
			Juegos.sonar(j, SoundEvents.SHIELD_BLOCK.value(), 0.7F, 1.2F);
			return;
		}
		this.vida -= cuanto;
		this.polvo(cuanto > 1 ? ParticleTypes.CRIT : ParticleTypes.DAMAGE_INDICATOR, this.pies().add(0, 2.4, 0), cuanto > 1 ? 10 : 2, 0.9, 0.8, 0.2);
		this.nivel.playSound(null, j.blockPosition(), SoundEvents.CREEPER_HURT, SoundSource.HOSTILE, 0.8F, cuanto > 1 ? 0.8F : 0.6F);
		if (this.vida <= 0) {
			this.vida = 0;
			return;
		}
		if (this.fase < FASES.length && this.vida <= this.total * FASES[this.fase]) {
			this.siguienteFase();
		}
	}

	// --- Reglas --------------------------------------------------------------------------------------------------------

	@Override
	void golpe(Jugador a, Jugador v) {
	}

	@Override
	String frase(Jugador p) {
		return this.elegir(p, FRASES, new String[0]);
	}

	@Override
	String linea(Jugador p) {
		return p.vivo || !p.juega ? super.linea(p) : this.etapa == Etapa.REY ? "&fVuelves si acaban con la próxima guardia del rey" : "&fVuelves en cuanto acaben con la oleada";
	}

	@Override
	String barra() {
		int n = this.cola.size() + this.tropa.size();
		return switch (this.etapa) {
			case OLEADA -> "&eOleada " + this.oleada + " de " + OLEADAS + " &7· &f" + (n == 1 ? "Queda 1 enemigo" : "Quedan " + n + " enemigos");
			case PAUSA -> this.oleada == 0 ? "&fEl Rey Creeper" : this.oleada < OLEADAS ? "&fViene la oleada " + (this.oleada + 1) : "&fEl portón se mueve";
			default -> "&aRey Creeper" + (this.hace == Hace.GUARDIA ? " &7· &eProtegido por " + this.escolta.size() + (this.escolta.size() == 1 ? " guardia" : " guardias") : "")
				+ (this.t > DURA - 60 * 20 ? " &7· &c" + Math.max(0, (DURA - this.t) / 20) + " s" : "");
		};
	}

	@Override
	float queda() {
		return switch (this.etapa) {
			case OLEADA -> (float) (this.cola.size() + this.tropa.size()) / Math.max(1, this.deLaOleada);
			case PAUSA -> 1;
			default -> this.total == 0 ? 1 : (float) (this.vida / this.total);
		};
	}

	@Override
	boolean acabada() {
		return this.t > 1 && (this.vida <= 0 || this.vivos().isEmpty() || this.t >= DURA);
	}

	@Override
	void rematar() {
		this.bombas.forEach(Entity::discard);
		this.bombas.clear();
		this.cola.clear();
		this.jefe.hincha(0);
		if (this.gana()) {
			for (Mob m : this.tropa) {
				this.polvo(ParticleTypes.POOF, m.position().add(0, 1, 0), 14, 0.3, 0.6, 0.05);
				m.discard();
			}
			this.tropa.clear();
			this.decir("Vale, cabrones, la corona es vuestra. Pero el castillo tiene hipoteca.");
			this.jefe.gesto(Gesto.MUERE);
			this.polvo(ParticleTypes.EXPLOSION, this.pies().add(0, 2, 0), 12, 1.6, 1.6, 0);
			this.polvo(ParticleTypes.TOTEM_OF_UNDYING, this.cabeza(), 200, 1, 1.5, 0.7);
			this.sonido(SoundEvents.CREEPER_DEATH, 2, 0.5F);
		} else {
			this.tropa.forEach(m -> m.setTarget(null));
			this.decir("¿Ya está? Pues recoged a vuestros muertos, que esto no se limpia solo.");
			this.sonido(SoundEvents.PILLAGER_CELEBRATE, 1.6F, 0.7F);
		}
	}

	@Override
	void despues() {
		this.jefe.tick();
	}

	@Override
	void recoger() {
		if (this.jefe != null) {
			this.jefe.quitar();
			this.jefe = null;
			this.limpiar();
		}
		this.bombas.forEach(Entity::discard);
		this.bombas.clear();
		this.tropa.forEach(Entity::discard);
		this.tropa.clear();
	}
}
