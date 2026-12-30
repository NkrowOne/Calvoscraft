package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.CreeperCalvo;
import gg.calvos.craft.ciudad.CreeperCalvo.Gesto;
import gg.calvos.craft.ciudad.CreeperCalvo.Peluquin;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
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
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** El Creeper calvo: todos contra él, en su barbería. Tres vidas cada uno, y quien las pierde vuelve si los demás aguantan hasta la siguiente fase. */
public final class Barberia extends Partida {
	private static final int DURA = 5 * 60 * 20;
	private static final int VIDAS = 3;
	/** Aguante: una parte fija y otra por cada jugador. */
	private static final int AGUANTE = 40, POR_JUGADOR = 40;
	private static final double RADIO = 15.5;
	private static final double EXPLOSION = 6.5, GOMINA = 2.8;
	private static final double[] FASES = {0.66, 0.33};
	private static final ParticleOptions ROJO = new DustParticleOptions(0xFF3B30, 1.6F);
	private static final String[] FRASES = {
		"%s se ha quedado sin pelo y sin vidas.", "%s ha salido de la barbería con los pies por delante.", "A %s le han hecho un rapado al cero. Entero.",
		"%s pidió solo las puntas.", "%s se ha llevado un repaso de la hostia."
	};

	private enum Hace {
		ANDA, HINCHA, APUNTA, EMBISTE, MAREO, BRILLO, POSA, GOMINA, PELUQUINES
	}

	private final Map<Jugador, Integer> vidas = new HashMap<>();
	private final List<Peluquin> peluquines = new ArrayList<>();
	private final List<Bomba> bombas = new ArrayList<>();
	private CreeperCalvo jefe;
	private double vida, total;
	private Hace hace = Hace.ANDA;
	/** Lo último que hizo, para no repetirse. */
	private Hace antes = Hace.ANDA;
	/** Cuándo empezó y cuánto dura lo que hace. */
	private int desde, dura = 60;
	private int fase;
	private int porSalir;
	private Jugador objetivo;
	private double vx, vz;
	private float giro;

	Barberia(ServerLevel nivel) {
		super(Tipo.CREEPER, nivel);
	}

	@Override
	boolean juntos() {
		return true;
	}

	@Override
	boolean gana() {
		return this.vida <= 0;
	}

	@Override
	ItemStack arma() {
		return objeto(Items.IRON_SWORD, "&fNavaja de barbero", "&7Golpea al Creeper calvo. Si está mareado, el doble");
	}

	@Override
	void equipar(Jugador p) {
		super.equipar(p);
		this.vidas.putIfAbsent(p, VIDAS);
	}

	@Override
	void preparar() {
		this.jefe = new CreeperCalvo(this.nivel, this.cx + 0.5, this.suelo + 1, 0.5);
	}

	private void decir(String que) {
		this.todos.forEach(p -> p.j.sendSystemMessage(Texto.de("&a&lCreeper calvo&7: &f" + que)));
	}

	// --- Lo que hace --------------------------------------------------------------------------------------

	private void pasar(Hace a, int cuanto) {
		this.hace = a;
		this.desde = this.t;
		this.dura = cuanto;
		this.jefe.gesto(a == Hace.HINCHA ? Gesto.HINCHA : a == Hace.MAREO ? Gesto.MAREO : a == Hace.EMBISTE ? Gesto.EMBISTE : Gesto.NADA);
	}

	private boolean furioso() {
		return this.fase == FASES.length;
	}

	@Override
	void tick() {
		if (this.t == 1) {
			this.total = this.vida = AGUANTE + POR_JUGADOR * Math.max(1, this.jugaban());
			this.decir("¿Quién tiene cita? De aquí se sale calvo o no se sale.");
			this.pasar(Hace.ANDA, 50);
		}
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
			case GOMINA -> this.engominar(va);
			case PELUQUINES -> this.taparse(va);
		}
		this.bombas.removeIf(this::caer);
		this.correr();
		this.jefe.tick();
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
	}

	private void quieto() {
		this.jefe.llevar(this.jefe.x(), this.jefe.z(), this.giro);
	}

	private void andar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 9);
		double d = this.hasta(this.objetivo), v = d < 2.4 ? 0 : this.furioso() ? 0.19 : 0.14, a = Math.toRadians(this.giro);
		this.llevar(this.jefe.x() - Math.sin(a) * v, this.jefe.z() + Math.cos(a) * v);
		if (v > 0 && va % 8 == 0) {
			this.sonido(SoundEvents.IRON_GOLEM_STEP, 0.9F, 0.7F);
		}
		// A quien se le pega demasiado lo aparta con la barriga; no hace daño.
		if (va % 12 == 0) {
			for (Jugador p : this.vivos()) {
				if (this.hasta(p) < 1.5) {
					empujar(p, p.j.getX() - this.jefe.x(), p.j.getZ() - this.jefe.z(), 0.45, 0.2);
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
		List<Hace> l = new ArrayList<>(List.of(Hace.HINCHA, Hace.APUNTA, Hace.BRILLO, Hace.GOMINA));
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
				this.avisar("&e&l¡Se está sacando brillo! &fNo le mires la calva", 40);
				this.suena(SoundEvents.BEACON_POWER_SELECT, 1.4F);
				this.pasar(h, 38);
			}
			default -> {
				this.avisar("&d&l¡Gomina explosiva! &fSal de los círculos", 40);
				this.pasar(h, 20);
			}
		}
	}

	private void circulo(ParticleOptions que, double x, double z, double r, int puntos) {
		for (int i = 0; i < puntos; i++) {
			double a = Math.PI * 2 * i / puntos + this.t * 0.02;
			this.polvo(que, new Vec3(x + Math.cos(a) * r, this.suelo + 1.15, z + Math.sin(a) * r), 1, 0, 0, 0);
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
		this.reventar(this.pies(), EXPLOSION, 1.15);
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
			for (int k = 2; k < 30; k += 2) {
				double x = this.jefe.x() + this.vx * k, z = this.jefe.z() + this.vz * k;
				if (Math.hypot(x - this.cx, z) < RADIO + 2.5) {
					this.polvo(ROJO, new Vec3(x, this.suelo + 1.2, z), 2, 0.15, 0.02, 0);
				}
			}
		}
		if (va >= this.dura) {
			this.pasar(Hace.EMBISTE, 60);
		}
	}

	private void embestir(int va) {
		double x = this.jefe.x() + this.vx * 0.78, z = this.jefe.z() + this.vz * 0.78;
		this.llevar(x, z);
		this.polvo(ParticleTypes.CLOUD, this.pies(), 3, 0.6, 0.1, 0.02);
		if (va % 4 == 0) {
			this.sonido(SoundEvents.RAVAGER_STEP, 1.4F, 0.9F);
		}
		for (Jugador p : this.vivos()) {
			if (this.hasta(p) < 2.3 && p.j.getY() < this.suelo + 5) {
				this.herir(p, this.vx, this.vz, 1.3);
			}
		}
		if (Math.hypot(x - this.cx - 0.5, z - 0.5) >= RADIO || va >= this.dura) {
			this.sonido(SoundEvents.ANVIL_LAND, 1, 0.7F);
			this.polvo(ParticleTypes.EXPLOSION, this.cabeza(), 3, 0.8, 0.6, 0);
			this.avisar("&a&l¡Está mareado! &fDale ahora: el doble de daño", 70);
			this.pasar(Hace.MAREO, this.furioso() ? 55 : 75);
		}
	}

	private void brillar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 5);
		this.quieto();
		this.polvo(ParticleTypes.END_ROD, this.cabeza().add(0, 0.8, 0), 3, 0.8, 0.3, 0.05);
		if (va < this.dura) {
			return;
		}
		this.polvo(ParticleTypes.FIREWORK, this.cabeza().add(0, 0.8, 0), 80, 0.4, 0.4, 0.4);
		this.suena(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.2F);
		int caidos = 0;
		for (Jugador p : this.vivos()) {
			if (p.j.getLookAngle().dot(this.cabeza().subtract(p.j.getEyePosition()).normalize()) > 0.62) {
				p.j.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false));
				Juegos.titulo(p.j, "&f&l✦", "&eTe ha deslumbrado", 0, 25, 10);
				caidos++;
			}
		}
		this.avisar(caidos == 0 ? "&aNadie ha mirado. &fSe queda posando: aprovecha" : "&fSe queda posando: aprovecha", 45);
		this.pasar(Hace.POSA, 50);
	}

	private void engominar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 6);
		this.quieto();
		if (va < this.dura) {
			return;
		}
		List<Jugador> l = new ArrayList<>(this.vivos());
		java.util.Collections.shuffle(l);
		int n = Math.min(9, 3 + l.size() / 3 + (this.furioso() ? 2 : 0));
		for (int i = 0; i < n; i++) {
			// Una a cada uno; las que sobran, al azar.
			double a = this.azar.nextDouble() * Math.PI * 2, r = Math.sqrt(this.azar.nextDouble()) * (RADIO - 1);
			double x = i < l.size() ? l.get(i).j.getX() : this.cx + Math.cos(a) * r, z = i < l.size() ? l.get(i).j.getZ() : Math.sin(a) * r;
			this.bombas.add(new Bomba(this.nivel, this.cabeza(), new Vec3(x, this.suelo + 1, z), this.t + i * 2));
		}
		this.sonido(SoundEvents.SLIME_ATTACK, 1.6F, 0.6F);
		this.pasar(Hace.ANDA, 55);
	}

	/** Un bote de gomina por el aire. En las dos ediciones se ve como dinamita encendida. */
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
			this.circulo(ROJO, b.a.x, b.a.z, GOMINA, 16);
		}
		if (k < 1) {
			return false;
		}
		this.reventar(b.a, GOMINA, 0.8);
		this.polvo(ParticleTypes.EXPLOSION, b.a.add(0, 0.6, 0), 2, 0.6, 0.2, 0);
		this.nivel.playSound(null, b.a.x, b.a.y, b.a.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8F, 1.4F);
		b.discard();
		return true;
	}

	// --- Los peluquines -----------------------------------------------------------------------------------------

	private void siguienteFase() {
		this.fase++;
		this.porSalir = Math.min(14, 3 + (int) this.vivos().size());
		this.decir(this.fase == 1 ? "¡Mi calva! ¡Que no me la mire nadie! ¡Peluquines, a mí!" : "¡Me cago en el champú anticaída! ¡Otra vez, peluquines, joder!");
		this.avisar("&e&l¡Peluquines! &fQue no lleguen a su cabeza: lo curan", 80);
		this.suena(SoundEvents.PILLAGER_CELEBRATE, 0.8F);
		this.jefe.hincha(0);
		this.pasar(Hace.PELUQUINES, 16 * 20);
	}

	/** Se va al centro a esperarlos; mientras, no se le puede hacer daño. */
	private void taparse(int va) {
		double dx = this.cx + 0.5 - this.jefe.x(), dz = 0.5 - this.jefe.z(), d = Math.hypot(dx, dz);
		if (d > 0.4) {
			this.mirar(this.cx + 0.5, 0.5, 20);
			this.llevar(this.jefe.x() + dx / d * Math.min(d, 0.35), this.jefe.z() + dz / d * Math.min(d, 0.35));
		} else {
			this.giro += 6;
			this.quieto();
		}
		if (va % 10 == 0) {
			this.circulo(ParticleTypes.ENCHANT, this.jefe.x(), this.jefe.z(), 2.2, 14);
		}
		if (va > 30 && va % 7 == 0 && this.porSalir > 0) {
			this.porSalir--;
			double a = this.azar.nextDouble() * Math.PI * 2;
			this.peluquines.add(new Peluquin(
				this.nivel, Peluquin.COLORES.get(this.azar.nextInt(Peluquin.COLORES.size())), this.cx + 0.5 + Math.cos(a) * (RADIO + 1), this.suelo + 1, 0.5 + Math.sin(a) * (RADIO + 1)
			));
		}
		if (va > 40 && this.porSalir == 0 && this.peluquines.isEmpty() || va >= this.dura) {
			this.jefe.despeinar();
			this.volver();
			this.seguir();
		}
	}

	private void correr() {
		for (Peluquin q : List.copyOf(this.peluquines)) {
			double dx = this.jefe.x() - q.x, dz = this.jefe.z() - q.z, d = Math.hypot(dx, dz), v = this.furioso() ? 0.17 : 0.14;
			if (d < 1.6) {
				this.vida = Math.min(this.total, this.vida + this.total * 0.03);
				this.jefe.ponerse(q.color);
				this.polvo(ParticleTypes.HEART, this.cabeza(), 6, 0.8, 0.5, 0);
				this.sonido(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.5F, 0.8F);
				this.quitar(q);
			} else {
				q.llevar(q.x + dx / d * v, q.z + dz / d * v, (float) Math.toDegrees(Math.atan2(-dx, dz)));
			}
		}
	}

	private void quitar(Peluquin q) {
		q.quitar();
		this.peluquines.remove(q);
	}

	/** Si los demás han aguantado, los eliminados vuelven con una vida. */
	private void volver() {
		int n = 0;
		for (Jugador p : this.todos) {
			if (p.juega && !p.vivo && Juegos.volver(p, this.salida(n, 8))) {
				this.vidas.put(p, 1);
				n++;
			}
		}
		if (n > 0) {
			this.avisar(n == 1 ? "&a&lVuelve un compañero &fcon una vida" : "&a&lVuelven " + n + " compañeros &fcon una vida", 50);
		}
	}

	// --- Daño -----------------------------------------------------------------------------------------------------

	private void sonido(SoundEvent cual, float fuerza, float tono) {
		this.nivel.playSound(null, this.jefe.x(), this.suelo + 3, this.jefe.z(), cual, SoundSource.HOSTILE, fuerza, tono);
	}

	private void reventar(Vec3 donde, double radio, double fuerza) {
		for (Jugador p : this.vivos()) {
			if (Math.hypot(p.j.getX() - donde.x, p.j.getZ() - donde.z) < radio) {
				this.herir(p, p.j.getX() - donde.x, p.j.getZ() - donde.z, fuerza);
			}
		}
	}

	private void herir(Jugador p, double x, double z, double fuerza) {
		if (this.t - p.golpeado < 35) {
			return;
		}
		p.golpeado = this.t;
		int quedan = this.vidas.merge(p, -1, Integer::sum);
		empujar(p, x, z, fuerza, 0.5);
		float desde = (float) Math.toDegrees(Math.atan2(-z, -x)) - p.j.getYRot();
		this.todos.forEach(q -> q.j.connection.send(new ClientboundHurtAnimationPacket(p.j.getId(), desde)));
		this.nivel.playSound(null, p.j.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1, 1);
		if (quedan == 1) {
			Juegos.titulo(p.j, "", "&cTe queda una vida", 0, 30, 10);
		}
	}

	@Override
	void tocar(Jugador a, Entity e) {
		if (this.t - a.golpea < 8) {
			return;
		}
		a.golpea = this.t;
		for (Peluquin q : List.copyOf(this.peluquines)) {
			if (q.es(e)) {
				this.polvo(ParticleTypes.POOF, new Vec3(q.x, this.suelo + 1.6, q.z), 12, 0.3, 0.3, 0.05);
				this.nivel.playSound(null, a.j.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1, 1.2F);
				this.quitar(q);
				return;
			}
		}
		if (this.jefe.es(e)) {
			this.danar(a.j, this.hace == Hace.MAREO || this.hace == Hace.POSA ? 2 : 1);
		}
	}

	@Override
	void tomate(ServerPlayer j, Entity e) {
		if (this.jefe != null && this.jefe.es(e)) {
			this.danar(j, 0.5);
		}
	}

	private void danar(ServerPlayer j, double cuanto) {
		if (this.vida <= 0 || this.t < 1) {
			return;
		}
		if (this.hace == Hace.PELUQUINES) {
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
	boolean caido(ServerPlayer j) {
		return this.todos.stream().anyMatch(p -> p.j == j && p.vivo && this.vidas.getOrDefault(p, VIDAS) <= 0);
	}

	@Override
	String frase(Jugador p) {
		return this.elegir(p, FRASES, new String[0]);
	}

	@Override
	String linea(Jugador p) {
		String que = super.linea(p);
		if (!p.vivo) {
			return que;
		}
		int n = Math.max(0, this.vidas.getOrDefault(p, VIDAS));
		return "&c" + "❤".repeat(n) + "&8" + "❤".repeat(VIDAS - n) + (que.isEmpty() ? "" : " &7· " + que);
	}

	@Override
	String barra() {
		return "&aCreeper calvo &7· &f" + this.vivos().size() + " en pie" + (this.t > DURA - 60 * 20 ? " &7· &c" + Math.max(0, (DURA - this.t) / 20) + " s" : "");
	}

	@Override
	float queda() {
		return this.total == 0 ? 1 : (float) (this.vida / this.total);
	}

	@Override
	boolean acabada() {
		return this.t > 1 && (this.vida <= 0 || this.vivos().isEmpty() || this.t >= DURA);
	}

	@Override
	void rematar() {
		this.bombas.forEach(Entity::discard);
		this.bombas.clear();
		List.copyOf(this.peluquines).forEach(this::quitar);
		this.jefe.hincha(0);
		if (this.gana()) {
			this.decir("Vale, cabrones, vosotros ganáis... pero la propina no la devuelvo.");
			this.jefe.gesto(Gesto.MUERE);
			this.polvo(ParticleTypes.EXPLOSION, this.pies().add(0, 2, 0), 12, 1.6, 1.6, 0);
			this.polvo(ParticleTypes.TOTEM_OF_UNDYING, this.cabeza(), 200, 1, 1.5, 0.7);
			this.sonido(SoundEvents.CREEPER_DEATH, 2, 0.5F);
		} else {
			this.decir("El siguiente. Y que venga con el pelo lavado, que aquí no hacemos milagros.");
			this.sonido(SoundEvents.VILLAGER_CELEBRATE, 1.6F, 0.5F);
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
		this.bombas.forEach(Entity::discard);
		this.bombas.clear();
		List.copyOf(this.peluquines).forEach(this::quitar);
	}
}
