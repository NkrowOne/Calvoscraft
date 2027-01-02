package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Criatura;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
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
 * Su figura y sus movimientos los hace herramientas/criaturas/rey_creeper.py: si cambia lo que tarda un gesto, hay que cambiarlo aquí.
 */
public final class Fortaleza extends Oleadas {
	private static final int DURA = 14 * 60 * 20;
	/** Lo que se espera a que acaben con una oleada antes de mandar la siguiente. */
	private static final int AGUANTA = 75 * 20;
	/** Salud del rey: una parte fija y otra por cada jugador. */
	private static final int AGUANTE = 60, POR_JUGADOR = 45;
	private static final double EXPLOSION = 6.5, CARTUCHO = 2.8;
	/** Lo que le quita al rey cada cartucho devuelto, y desde dónde se puede golpear. */
	private static final double DEVUELTO = 5, CUBRE = 3, ALCANCE = 4.5;
	/** La tormenta: lo que tarda en cargarse, lo que avisa cada rayo antes de caer, cuántas tandas caen como mucho y lo que se descansa después. */
	private static final int CARGA = 40, AVISA = 110, TANDAS = 5, CALMA = 30 * 20;
	/** Lo que mide cada círculo azul y lo que le quita el rayo al rey. */
	private static final double CIRCULO = 3.4, DESCARGA = 8;
	private static final ParticleOptions AZUL = new DustParticleOptions(0x4FC3FF, 1.8F), CELESTE = new DustParticleOptions(0xD6F4FF, 1.2F);
	/** Para probar solo el final: con «tormenta» o «dinamita», el rey baja sin oleadas y ya en esa parte. */
	private static final String PRUEBA = System.getProperty("calvoscraft.rey", "");
	private static final double[] FASES = {0.66, 0.33};
	private static final String[] PROVOCA = {
		"¿Venís a mi casa sin invitación? Soltad a los muertos.", "¿Y los arqueros? ¡Que alguien despierte a los putos arqueros!", "Bonito escudo. A ver si aguanta ocho patas.",
		"Mis primos no saben abrazar despacio.", "Se acabó la broma. ¡Guardia real, traedme sus cojones en una bandeja!"
	};

	private static final List<Clase> REFUERZOS = List.of(Clase.ZOMBI, Clase.MOMIA, Clase.ESQUELETO, Clase.ARANA), ESCOLTA = List.of(Clase.GUARDIA, Clase.VERDUGO);

	private enum Etapa {
		OLEADAS, SALIDA, REY
	}

	/** Lo que hace, con su gesto. */
	private enum Hace {
		RUGE("ruge"), CARGA("ruge"), ANDA(null), HINCHA("hincha"), APUNTA("apunta"), EMBISTE("embiste"), MAREO("mareo"), BRILLO("brilla"), REVIENTA("revienta"), POSA("posa"), DINAMITA("dinamita"), GUARDIA("llama");

		private final String gesto;

		Hace(String gesto) {
			this.gesto = gesto;
		}
	}

	/** En tics, lo que tarda en abrir la boca cuando ruge, y lo que dura su mareo entero. */
	private static final int ABRE = 12, MAREADO = 75;

	/** Los que protegen al rey mientras no se le puede hacer daño. */
	private final Set<Mob> escolta = new HashSet<>();
	private final Set<Jugador> embestidos = new HashSet<>();
	private final List<Bomba> bombas = new ArrayList<>();
	/** Lleva electricidad encima. */
	private boolean cargado;
	/** Dónde va a caer cada rayo, cuándo, cuántas tandas van y desde cuándo puede empezar otra tormenta. */
	private final List<Vec3> circulos = new ArrayList<>();
	private int rayo, tandas, tormenta;
	private Etapa etapa = Etapa.OLEADAS;
	/** Cuándo empezó la etapa. */
	private int entra;
	private int refuerzo;

	private Criatura jefe;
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

	@Override
	int porParte() {
		return 10;
	}

	@Override
	String balance(boolean gana, int n) {
		return gana ? "&fEl Rey Creeper ha caído. " : "&fEl Rey Creeper conserva la corona. " + this.lasSuperadas(n);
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
		this.jefe = new Criatura(this.nivel, "rey_creeper", "cc_creeper", this.cx, this.suelo + 1, -29, 0).lejos(4);
	}

	private void decir(String que) {
		this.dentro().forEach(p -> p.j.sendSystemMessage(Texto.de("&a&lRey Creeper&7: &f" + que)));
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
		}
		if (this.t == 1 && !PRUEBA.isEmpty()) {
			this.probar();
		}
		switch (this.etapa) {
			case OLEADAS -> this.oleadas();
			case SALIDA -> this.entrar(this.t - this.entra);
			case REY -> this.reinar(this.t - this.entra);
		}
		this.mandar();
		this.cuidar();
		this.rejas.forEach(Reja::tick);
		this.bombas.removeIf(this::caer);
		this.jefe.mirar(this.objetivo == null || this.etapa != Etapa.REY ? null : this.objetivo.j);
		this.jefe.tick();
	}

	private void probar() {
		this.oleada = OLEADAS;
		this.fase = PRUEBA.equals("tormenta") ? FASES.length : 0;
		this.vida = this.total * (this.fase == 0 ? 1 : FASES[FASES.length - 1]);
		this.rejas.getFirst().abierta = true;
		this.pasar(Etapa.SALIDA);
	}

	@Override
	boolean sigue() {
		return this.oleada < OLEADAS;
	}

	@Override
	int aguanta() {
		return AGUANTA;
	}

	@Override
	void empezarOleada() {
		super.empezarOleada();
		this.decir(PROVOCA[this.oleada - 1]);
	}

	@Override
	String superada() {
		return this.oleada < OLEADAS ? "&a&l¡Oleada superada! &fRecuperas salud" : "&a&l¡Oleadas superadas! &fSe oyen pasos detrás del portón";
	}

	// --- El rey -------------------------------------------------------------------------------------------

	@Override
	void sinOleadas() {
		this.rejas.getFirst().abierta = true;
		this.dentro().forEach(p -> Juegos.titulo(p.j, "&a&lRey Creeper", "&fSe abre el portón", 5, 45, 10));
		this.suena(SoundEvents.ENDER_DRAGON_GROWL, 0.7F);
		this.decir("Ya bajo yo. Si quieres algo bien hecho, revienta tú mismo a la gente.");
		this.pasar(Etapa.SALIDA);
	}

	private void entrar(int va) {
		if (va < 30) {
			return;
		}
		this.giro = 0;
		this.jefe.llevar(this.cx, this.suelo + 1, Math.min(-13, this.jefe.z() + 0.2), 0);
		if (va % 9 == 0) {
			this.sonido(SoundEvents.RAVAGER_STEP, 2, 0.5F);
			this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()), this.pies(), 20, 1.4, 0.1, 0.1);
		}
		if (this.jefe.z() >= -13) {
			this.rejas.getFirst().abierta = false;
			this.refuerzo = this.t + 15 * 20;
			this.pasar(Etapa.REY);
			this.pasar(Hace.RUGE, 40);
		}
	}

	/** Se presenta: aparta a quien tenga delante y se abren las demás rejas. */
	private void rugir(int va) {
		this.quieto();
		if (va == ABRE) {
			this.sonido(SoundEvents.RAVAGER_ROAR, 2, 0.6F);
			for (Jugador p : this.vivos()) {
				if (this.hasta(p) < 8) {
					empujar(p, p.j.getX() - this.jefe.x(), p.j.getZ() - this.jefe.z(), 1, 0.4);
				}
			}
			for (int i = 1; i < 4; i++) {
				this.rejas.get(i).abierta = true;
			}
		}
		if (va >= this.dura) {
			this.pasar(Hace.ANDA, 20);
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
		if (a.gesto == null) {
			this.jefe.gesto(null, 1);
		} else if (a == Hace.DINAMITA || a == Hace.GUARDIA) { // Duran más, o menos, que lo que hace: al acabar se sueltan solos.
			this.jefe.una(a.gesto, 1);
		} else {
			this.jefe.gesto(a.gesto, a == Hace.MAREO ? (float) MAREADO / cuanto : 1);
		}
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
		if (this.cargado) {
			this.chispear();
		}
		int va = this.t - this.desde;
		switch (this.hace) {
			case CARGA -> this.cargar(va);
			case RUGE -> this.rugir(va);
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
			case REVIENTA, POSA -> {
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
		this.jefe.llevar(this.cx + 0.5 + (x - this.cx - 0.5) * k, this.suelo + 1, 0.5 + (z - 0.5) * k, this.giro);
		this.aplastar(this.jefe.x(), this.jefe.z());
	}

	private void quieto() {
		this.jefe.llevar(this.jefe.x(), this.suelo + 1, this.jefe.z(), this.giro);
	}

	/** Si acaba de lanzar la dinamita, antes se recoloca. */
	private void andar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 9);
		double d = this.hasta(this.objetivo), v = d < (this.cargado ? 1.4 : 2.4) || this.jefe.haciendo() != null ? 0 : this.furioso() ? 0.2 : 0.15, a = Math.toRadians(this.giro);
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
		if (va >= this.dura && !this.cargado) {
			this.atacar();
		}
	}

	private void seguir() {
		this.elegir();
		this.pasar(Hace.ANDA, (this.furioso() ? 28 : 45) + this.azar.nextInt(25));
	}

	private void atacar() {
		if (this.furioso() && this.t >= this.tormenta) {
			this.avisar("&b&l¡Tormenta! &fEl rey se carga de electricidad", CARGA);
			this.decir("¿Oís eso? Es mi factura de la luz. Y la vais a pagar vosotros.");
			this.cielo(true);
			this.pasar(Hace.CARGA, CARGA);
			return;
		}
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
				this.avisar("&d&l¡Dinamita! &fGolpea los TNT con el escudo puesto y rebotarán contra él", 55);
				this.pasar(h, 20);
			}
		}
	}

	private void hinchar(int va) {
		this.quieto();
		if (va % 2 == 0) {
			this.jefe.valor("hincha", (float) va / this.dura);
		}
		if (va % 5 == 0) {
			this.circulo(ROJO, this.jefe.x(), this.jefe.z(), EXPLOSION, 36);
		}
		if (va < this.dura) {
			return;
		}
		this.jefe.valor("hincha", 0);
		this.reventar(this.pies(), EXPLOSION, 12, 1.1);
		this.polvo(ParticleTypes.EXPLOSION, this.pies().add(0, 1.5, 0), 14, 3, 1, 0);
		this.sonido(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.8F);
		this.pasar(Hace.REVIENTA, 25);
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
			this.pasar(Hace.MAREO, this.furioso() ? 55 : MAREADO);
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
		// Sigue con el gesto: le queda volver a su sitio.
		this.hace = Hace.ANDA;
		this.desde = this.t;
		this.dura = 55;
	}

	/** Un cartucho por el aire. En las dos ediciones se ve como dinamita encendida. */
	private static final class Bomba extends PrimedTnt {
		private static final int VUELO = 40, VUELTA = 12;
		private final Vec3 a;
		private Vec3 de;
		private int sale;
		/** Quién se la ha devuelto al rey, o null. */
		private ServerPlayer devuelta;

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
		if (b.devuelta != null) {
			return this.volver(b);
		}
		double k = Mth.clamp((double) (this.t - b.sale) / Bomba.VUELO, 0, 1);
		Vec3 p = b.de.lerp(b.a, k);
		b.setPos(p.x, p.y + 5 * 4 * k * (1 - k), p.z);
		b.needsSync = true;
		if (k < 1 && this.devolver(b)) {
			return false;
		}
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

	/** Con el escudo puesto, rebota si se golpea cerca de ella o si se espera con él en alto, mirando hacia ella y sin más puntería: en el móvil sería muy difícil. El escudo es prestado y no se gasta. @return si se la ha devuelto alguien */
	private boolean devolver(Bomba b) {
		Vec3 c = b.position().add(0, 0.5, 0);
		for (Jugador p : this.vivos()) {
			Vec3 d = c.subtract(p.j.getEyePosition());
			double mira = d.normalize().dot(p.j.getLookAngle());
			boolean golpea = conEscudo(p.j) && p.j.isSwinging() && p.j.getSwingAnimation(1) < 0.5F && d.length() < ALCANCE && mira > 0.75;
			if (golpea || p.j.isBlocking() && d.length() < CUBRE && mira > 0.5) {
				this.devolver(b, p.j);
				return true;
			}
		}
		return false;
	}

	private static boolean conEscudo(ServerPlayer j) {
		return j.getOffhandItem().is(Items.SHIELD) || j.getMainHandItem().is(Items.SHIELD);
	}

	private void devolver(Bomba b, ServerPlayer j) {
		b.devuelta = j;
		b.de = b.position();
		b.sale = this.t;
		b.setFuse(Bomba.VUELTA + 10);
		this.nivel.playSound(null, j.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1, 0.8F);
		this.polvo(ParticleTypes.CRIT, b.position().add(0, 0.5, 0), 20, 0.3, 0.3, 0.4);
	}

	/** De vuelta al rey. El primero lo marea; los que llegan mientras lo está le hacen el doble de daño, pero no alargan el mareo. @return si ya ha llegado */
	private boolean volver(Bomba b) {
		double k = Mth.clamp((double) (this.t - b.sale) / Bomba.VUELTA, 0, 1);
		Vec3 p = b.de.lerp(this.cabeza().add(0, -1, 0), k).add(0, 4 * k * (1 - k), 0);
		b.setPos(p);
		b.needsSync = true;
		this.polvo(ParticleTypes.FLAME, p.add(0, 0.5, 0), 3, 0.1, 0.1, 0.02);
		if (k < 1) {
			return false;
		}
		b.discard();
		this.polvo(ParticleTypes.EXPLOSION, p, 4, 0.8, 0.8, 0);
		this.sonido(SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 1.2F);
		this.danar(b.devuelta, this.hace == Hace.MAREO ? 2 * DEVUELTO : DEVUELTO);
		if (this.vida > 0 && !this.cargado && !Set.of(Hace.GUARDIA, Hace.RUGE, Hace.CARGA, Hace.MAREO).contains(this.hace)) {
			this.avisar("&a&l¡Dinamita devuelta! &e" + Parcelas.nombre(b.devuelta.getUUID()) + " &flo ha mareado: el doble de daño", 60);
			this.jefe.valor("hincha", 0);
			this.pasar(Hace.MAREO, this.furioso() ? 55 : MAREADO);
		}
		return true;
	}

	// --- La tormenta ----------------------------------------------------------------------------------------------

	/** Ruge mientras le cae la electricidad encima. */
	private void cargar(int va) {
		this.quieto();
		if (va % 2 == 0) {
			this.polvo(ParticleTypes.ELECTRIC_SPARK, this.pies().add(0, 2.4, 0), 14, 1.1, 1.6, 0.3);
		}
		if (va == ABRE) {
			this.relampago(this.pies());
			this.sonido(SoundEvents.RAVAGER_ROAR, 2, 0.5F);
		}
		if (va >= this.dura) {
			this.cargado = true;
			this.tandas = 0;
			this.perseguir();
			this.pasar(Hace.ANDA, 0);
			this.nuevosCirculos();
		}
	}

	/** Cargado no hace otra cosa que ir detrás de uno, que lo sabe. */
	private void perseguir() {
		this.elegir();
		if (this.objetivo != null) {
			Juegos.titulo(this.objetivo.j, "&b&l¡Va a por ti!", "&fLlévalo a un círculo azul", 0, 50, 10);
		}
	}

	/** Dos, lejos del rey y del borde, para que haya que llevarlo; con mucha gente, tres. */
	private void nuevosCirculos() {
		this.circulos.clear();
		this.tandas++;
		for (int i = 0; i < 80 && this.circulos.size() < (this.son > 8 ? 3 : 2); i++) {
			double a = this.azar.nextDouble() * Math.PI * 2, r = Math.sqrt(this.azar.nextDouble()) * (RADIO - 4);
			Vec3 c = new Vec3(this.cx + 0.5 + Math.cos(a) * r, this.suelo + 1, 0.5 + Math.sin(a) * r);
			double d = Math.hypot(c.x - this.jefe.x(), c.z - this.jefe.z());
			if (d > 6 && d < 15 && this.circulos.stream().noneMatch(o -> o.distanceTo(c) < CIRCULO * 2.5)) {
				this.circulos.add(c);
			}
		}
		this.rayo = this.t + AVISA;
		this.avisar("&b&l¡Al círculo azul! &fLleva allí al rey antes de que caiga el rayo", AVISA);
	}

	private void chispear() {
		if (!this.objetivo.vivo || this.t % 200 == 0) {
			this.perseguir();
		}
		if (this.t % 3 == 0) {
			this.polvo(ParticleTypes.ELECTRIC_SPARK, this.pies().add(0, 2.4, 0), 6, 0.9, 1.5, 0.15);
			this.polvo(CELESTE, this.pies().add(0, 2.4, 0), 3, 1, 1.5, 0);
		}
		if (this.t % 20 == 0) {
			this.sonido(SoundEvents.BEACON_AMBIENT, 1, 1.8F);
		}
		int queda = this.rayo - this.t;
		for (Vec3 c : this.circulos) {
			if (this.t % 4 == 0) {
				this.circulo(AZUL, c.x, c.z, CIRCULO, 26);
				// El de dentro se cierra: cuando llega al centro, cae.
				this.circulo(CELESTE, c.x, c.z, Math.max(0.2, CIRCULO * queda / AVISA), 14);
			}
			if (this.t % 6 == 0) {
				this.polvo(ParticleTypes.ELECTRIC_SPARK, c.add(0, 1 + this.azar.nextDouble() * 5, 0), 3, 0.15, 0.8, 0.02);
			}
			if (queda == 20) {
				this.sonido(c.x, c.z, SoundEvents.TRIDENT_THUNDER.value(), 0.5F, 1.8F);
			}
		}
		if (queda > 0) {
			return;
		}
		boolean dentro = false;
		for (Vec3 c : this.circulos) {
			this.relampago(c);
			this.reventar(c, CIRCULO, 6, 0.6);
			dentro |= Math.hypot(c.x - this.jefe.x(), c.z - this.jefe.z()) < CIRCULO + 0.4;
		}
		if (dentro) {
			this.descargar();
		} else if (this.tandas < TANDAS) {
			this.nuevosCirculos();
		} else {
			this.avisar("&fLa tormenta se aleja", 50);
			this.despejar();
			this.seguir();
		}
	}

	/** El rayo se lleva la electricidad y lo deja mareado. */
	private void descargar() {
		this.despejar();
		this.polvo(ParticleTypes.EXPLOSION, this.pies().add(0, 2, 0), 6, 1, 1.4, 0);
		this.polvo(ParticleTypes.ELECTRIC_SPARK, this.pies().add(0, 2.4, 0), 90, 1.2, 1.8, 0.9);
		this.avisar("&a&l¡Descargado! &fEstá mareado: el doble de daño", 70);
		this.decir("¡Me cago en la compañía eléctrica!");
		this.pasar(Hace.MAREO, MAREADO);
		this.danar(this.objetivo.j, DESCARGA);
	}

	private void despejar() {
		this.cargado = false;
		this.circulos.clear();
		this.tormenta = this.t + CALMA;
		this.cielo(false);
	}

	/** Solo el resplandor y el trueno: ni prende nada ni hace daño. */
	private void relampago(Vec3 p) {
		LightningBolt r = EntityTypes.LIGHTNING_BOLT.create(this.nivel, EntitySpawnReason.EVENT);
		r.setVisualOnly(true);
		r.setPos(p);
		this.nivel.addFreshEntity(r);
	}

	/** Se nubla, solo para los que están aquí. Quien se va antes cambia de mundo, y allí tiene su tiempo. */
	private void cielo(boolean cubierto) {
		for (Jugador p : this.dentro()) {
			p.j.connection.send(new ClientboundGameEventPacket(cubierto ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING, 0));
			p.j.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, cubierto ? 1 : 0));
			p.j.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, cubierto ? 1 : 0));
		}
	}

	// --- La guardia -----------------------------------------------------------------------------------------------

	private void siguienteFase() {
		this.fase++;
		this.decir(this.fase == 1 ? "¡Eso ha dolido, joder! ¡Guardias! ¿Para qué cojones os pago?" : "¡La corona no! ¡Todos aquí! ¡Que no quede ni uno vivo!");
		this.avisar("&e&l¡Llama a su guardia! &fAcabad con ella: él no recibe daño", 90);
		this.suena(SoundEvents.RAID_HORN.value(), 0.8F);
		this.jefe.valor("hincha", 0);
		int n = Math.min(24, 2 + (int) Math.round(this.son * 0.7));
		for (int i = 0; i < n; i++) {
			this.escolta.add(this.nacer(ESCOLTA.get(i % 2), 1 + i % 3));
		}
		if (this.furioso()) {
			this.escolta.add(this.nacer(Clase.CAPITAN, 2));
		}
		this.pasar(Hace.GUARDIA, 40 * 20);
	}

	/** Llama a los suyos y espera en el centro; mientras le quede guardia, no se le puede hacer daño. */
	private void guardarse(int va) {
		double dx = this.cx + 0.5 - this.jefe.x(), dz = 0.5 - this.jefe.z(), d = Math.hypot(dx, dz);
		if (Hace.GUARDIA.gesto.equals(this.jefe.haciendo())) {
			this.quieto();
		} else if (d > 0.4) {
			this.mirar(this.cx + 0.5, 0.5, 20);
			this.llevar(this.jefe.x() + dx / d * Math.min(d, 0.35), this.jefe.z() + dz / d * Math.min(d, 0.35));
		} else {
			if (this.jefe.haciendo() == null) {
				this.jefe.gesto("guardia", 1);
			}
			this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 2);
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
		if (e instanceof Bomba b && b.devuelta == null && conEscudo(a.j)) {
			this.devolver(b, a.j);
			return false;
		}
		if (this.jefe.es(e) && this.t - a.golpea >= 8) {
			a.golpea = this.t;
			this.danar(a.j, this.hace == Hace.MAREO || this.hace == Hace.POSA || this.hace == Hace.REVIENTA ? 2 : 1);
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
		if (this.cargado) {
			cuanto /= 2;
			this.polvo(ParticleTypes.ELECTRIC_SPARK, j.getEyePosition().add(j.getLookAngle()), 6, 0.2, 0.2, 0.1);
		}
		this.vida -= cuanto;
		this.jefe.encajar();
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
	String linea(Jugador p) {
		return p.vivo || !p.juega || this.etapa != Etapa.REY ? super.linea(p) : "&fVuelves si acaban con la próxima guardia del rey";
	}

	@Override
	String barra() {
		if (this.etapa == Etapa.OLEADAS) {
			return this.atacan() || this.oleada > 0 && this.sigue() ? super.barra() : this.oleada == 0 ? "&fEl Rey Creeper" : "&fEl portón se mueve";
		}
		return "&aRey Creeper" + (this.hace == Hace.GUARDIA ? " &7· &eProtegido por " + this.escolta.size() + (this.escolta.size() == 1 ? " guardia" : " guardias") : this.cargado ? " &7· &bCargado: recibe la mitad de daño" : "")
			+ (this.t > DURA - 60 * 20 ? " &7· &c" + Math.max(0, (DURA - this.t) / 20) + " s" : "");
	}

	@Override
	float queda() {
		return this.etapa == Etapa.OLEADAS ? super.queda() : this.total == 0 ? 1 : (float) (this.vida / this.total);
	}

	@Override
	boolean acabada() {
		return this.t > 1 && (this.vida <= 0 || this.vivos().isEmpty() || this.t >= DURA);
	}

	@Override
	void rematar() {
		if (this.cargado || this.hace == Hace.CARGA) {
			this.despejar();
		}
		this.bombas.forEach(Entity::discard);
		this.bombas.clear();
		this.cola.clear();
		this.jefe.valor("hincha", 0);
		if (this.gana()) {
			for (Mob m : this.tropa) {
				this.polvo(ParticleTypes.POOF, m.position().add(0, 1, 0), 14, 0.3, 0.6, 0.05);
				m.discard();
			}
			this.tropa.clear();
			this.decir("Vale, cabrones, la corona es vuestra. Pero el castillo tiene hipoteca.");
			this.jefe.mirar(null);
			this.jefe.gesto("muere", 1);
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
		}
		super.recoger();
		this.bombas.forEach(Entity::discard);
		this.bombas.clear();
	}
}
