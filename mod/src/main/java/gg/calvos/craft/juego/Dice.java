package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Simón dice: se obedece solo cuando lo dice él. Cada vez hay menos tiempo y más listos que se hacen pasar por Simón. */
final class Dice extends Partida {
	private static final int DURA = 4 * 60 * 20;
	/** Lo que hay para obedecer, al principio y como mínimo, y entre una orden y otra. */
	private static final int PLAZO = 72, PLAZO_MINIMO = 26, PAUSA = 28, PAUSA_MINIMA = 12;
	/** Con colores o con otros jugadores hay que correr. */
	private static final int PLAZO_CORRER = 48;
	/** Lo que se tarda en leer: hasta entonces moverse no cuenta. */
	private static final int LEER = 16;
	/** Lo que se ve volar a quien ha fallado. */
	private static final int VUELO = 16;
	private static final double CERCA = 3, MIRA = 50;
	private static final int DE_TRAMPA = 3;
	private static final String SIMON = "Simón dice";
	/** Los que mandan sin ser Simón; los últimos, solo cuando la cosa ya va deprisa. */
	private static final String[] OTROS = {"Tu cuñado dice", "Tu suegra dice", "Lo digo yo", "Ramón dice", "Limón dice", "Jamón dice", "Salmón dice", "Simón decía", "Simón no dice", "Simona dice"};
	private static final int FACILES = 4;
	private static final String[] PICAN = {
		"%s obedece a cualquiera. Así le va.", "%s no distingue a Simón de un jamón.", "%s ha picado como un pardillo.", "A %s se la han metido doblada.", "%s hace caso hasta a su suegra."
	};
	private static final String[] TARDAN = {
		"Simón ha hablado y %s estaba a por uvas.", "%s ha hecho lo que le ha salido de los cojones.", "%s ha llegado tarde, como siempre.", "%s va con más retraso que un tren de cercanías.",
		"%s tiene los reflejos en el culo."
	};

	private enum Orden {
		AGACHATE("¡Agáchate!", true, 1), SALTA("¡Salta!", true, 1), CIELO("¡Mira arriba!", true, 1), SUELO("¡Mira abajo!", true, 1),
		ROJO("&c¡Al rojo!", true, 1), AZUL("&9¡Al azul!", true, 1), AMARILLO("&e¡Al amarillo!", true, 1), VERDE("&a¡Al verde!", true, 1),
		QUIETO("¡Que no te muevas!", false, 1), VUELTA("¡Media vuelta!", false, 1), GOLPEA("¡Pega a alguien!", true, 2), PAREJAS("¡En parejas!", false, 3), SOLO("¡Aléjate!", false, 3);

		final String grito;
		/** Si vale para engañar: solo lo que nadie hace sin querer. */
		final boolean engana;
		/** Cuántos tienen que quedar. */
		final int desde;

		Orden(String grito, boolean engana, int desde) {
			this.grito = grito;
			this.engana = engana;
			this.desde = desde;
		}

		/** Su bloque, o null si no es de colores. */
		Block color() {
			return switch (this) {
				case ROJO -> Blocks.CONCRETE.red();
				case AZUL -> Blocks.CONCRETE.blue();
				case AMARILLO -> Blocks.CONCRETE.yellow();
				case VERDE -> Blocks.CONCRETE.lime();
				default -> null;
			};
		}

		boolean corre() {
			return this.color() != null || this == PAREJAS || this == SOLO || this == GOLPEA;
		}
	}

	/** Cómo estaba cada uno al oír la orden, y si la ha cumplido. */
	private static final class Suyo {
		Vec3 donde;
		boolean agachado;
		boolean color;
		float giro, alto;
		boolean hecho;
		/** Ha hecho lo que no debía. */
		boolean picado;
	}

	private final Map<BlockPos, BlockState> boca = new HashMap<>();
	private final Map<Jugador, Suyo> van = new HashMap<>();
	private final Set<Jugador> vuelan = new HashSet<>();
	private final Set<Jugador> pican = new HashSet<>();
	private final List<Orden> salen = new ArrayList<>();
	private Orden orden;
	private boolean vale;
	private int desde, plazo;
	private int sigue = 20;
	private int cae;
	private int ronda;
	private int trampas;
	private int cumplidas;

	Dice(ServerLevel nivel) {
		super(Tipo.DICE, nivel);
	}

	/** En la mitad de delante: así todos empiezan viendo al presentador. */
	@Override
	Vec3 salida(int i, int n) {
		double a = Math.toRadians(-10 + 200 * (i + 0.5) / n), r = n > 10 && i % 2 == 0 ? 9 : 14;
		return new Vec3(this.cx + 0.5 + Math.cos(a) * r, this.suelo + 1, 0.5 + Math.sin(a) * r);
	}

	@Override
	ItemStack arma() {
		// Una vara de blaze no: da el progreso de haberla conseguido.
		return objeto(Items.BREEZE_ROD, "&eMicrófono", "&7Empuja a los demás. Si Simón no te lo manda, tú verás");
	}

	@Override
	void preparar() {
		for (var e : this.datos.getAsJsonArray("boca")) {
			var l = e.getAsJsonArray();
			BlockPos p = new BlockPos(this.cx + l.get(0).getAsInt(), this.alto(l.get(1).getAsInt()), l.get(2).getAsInt());
			this.boca.put(p, this.nivel.getBlockState(p));
		}
	}

	private void hablar(boolean abre) {
		int abajo = this.boca.keySet().stream().mapToInt(BlockPos::getY).min().orElse(0);
		this.boca.forEach((p, b) -> this.nivel.setBlock(p, !abre ? b : (p.getY() <= abajo + 1 ? Blocks.CONCRETE.red() : Blocks.CONCRETE.black()).defaultBlockState(), Block.UPDATE_CLIENTS));
	}

	@Override
	void tick() {
		if (this.cae > 0 && this.t >= this.cae) {
			this.cae = 0;
			List<Jugador> l = this.vuelan.stream().filter(p -> p.vivo).toList();
			this.vuelan.clear();
			if (!l.isEmpty()) {
				Juegos.eliminar(l);
			}
		}
		if (this.orden == null) {
			if (this.t >= this.sigue && this.cae == 0) {
				this.mandar();
			}
			return;
		}
		int va = this.t - this.desde;
		if (va == 5 || va == 15) {
			this.hablar(false);
		} else if (va == 10) {
			this.hablar(true);
		}
		for (Jugador p : this.vivos()) {
			Suyo s = this.van.get(p);
			if (s != null && !s.picado) {
				this.mirar(p, s, va);
			}
		}
		if (va >= this.plazo) {
			this.juzgar();
		}
	}

	private boolean pisa(ServerPlayer j, Block color) {
		return color != null && this.nivel.getBlockState(new BlockPos(Mth.floor(j.getX()), this.suelo, Mth.floor(j.getZ()))).is(color);
	}

	private void mandar() {
		if (this.salen.isEmpty()) {
			this.salen.addAll(List.of(Orden.values()));
			Collections.shuffle(this.salen, new java.util.Random(this.azar.nextLong()));
		}
		int quedan = this.vivos().size();
		Orden o = this.salen.removeLast();
		if (quedan < o.desde) {
			return; // En el tic siguiente sale otra.
		}
		this.ronda++;
		// Las dos primeras son de verdad, y nunca hay más de dos trampas seguidas.
		this.vale = !o.engana || this.ronda <= 2 || this.trampas >= 2 || this.azar.nextInt(10) >= DE_TRAMPA + Math.min(2, this.ronda / 6);
		this.trampas = this.vale ? 0 : this.trampas + 1;
		this.orden = o;
		this.desde = this.t;
		this.plazo = Math.max(o.corre() ? PLAZO_CORRER : PLAZO_MINIMO, PLAZO - 3 * this.ronda);
		this.van.clear();
		for (Jugador p : this.vivos()) {
			Suyo s = new Suyo();
			s.donde = p.j.position();
			s.agachado = p.j.isShiftKeyDown();
			s.color = this.pisa(p.j, o.color());
			s.giro = p.j.getYRot();
			s.alto = p.j.getXRot();
			this.van.put(p, s);
		}
		int hasta = this.ronda < 7 ? FACILES : OTROS.length;
		String quien = this.vale ? SIMON : OTROS[this.azar.nextInt(hasta)];
		String grito = o.grito.startsWith("&") ? o.grito.substring(0, 2) + "&l" + o.grito.substring(2) : "&f&l" + o.grito;
		for (Jugador p : this.todos) {
			if (p.vivo) {
				Juegos.titulo(p.j, grito, "&f" + quien, 0, this.plazo, 4);
			}
		}
		this.avisar("&7" + quien + ": " + grito, this.plazo);
		this.suena(SoundEvents.VILLAGER_AMBIENT, 0.6F);
		this.suena(SoundEvents.NOTE_BLOCK_BIT.value(), 1.2F);
		this.hablar(true);
	}

	/** Si en este instante está haciendo lo que se manda. Lo de estar en un sitio se mira al final. */
	private boolean hace(Jugador p, Suyo s) {
		ServerPlayer j = p.j;
		return switch (this.orden) {
			case AGACHATE -> j.isShiftKeyDown() && !s.agachado;
			case SALTA -> !j.onGround() && j.getY() > this.suelo + 1.5;
			case CIELO -> j.getXRot() < -MIRA && s.alto >= -MIRA;
			case SUELO -> j.getXRot() > MIRA && s.alto <= MIRA;
			case VUELTA -> Math.abs(Mth.wrapDegrees(j.getYRot() - s.giro)) > 125;
			case ROJO, AZUL, AMARILLO, VERDE -> !this.vale && !s.color && this.pisa(j, this.orden.color());
			default -> false;
		};
	}

	private void mirar(Jugador p, Suyo s, int va) {
		// Quien ya lo estaba haciendo cumple con seguir así, y no pica por ello.
		if (s.agachado && !p.j.isShiftKeyDown()) {
			s.agachado = false;
		}
		if (this.orden == Orden.QUIETO) {
			if (va <= LEER) {
				s.donde = p.j.position();
			} else if (p.j.position().distanceTo(s.donde) > 0.6) {
				this.picar(p, s);
			}
			return;
		}
		if (this.orden.color() != null && this.vale) {
			s.hecho = this.pisa(p.j, this.orden.color());
			return;
		}
		boolean ya = this.orden == Orden.AGACHATE && s.agachado || this.orden == Orden.CIELO && s.alto < -MIRA && p.j.getXRot() < -MIRA || this.orden == Orden.SUELO && s.alto > MIRA && p.j.getXRot() > MIRA;
		if (this.vale ? ya || this.hace(p, s) : this.hace(p, s) && va > 2) {
			this.cumplir(p, s);
		}
	}

	private void cumplir(Jugador p, Suyo s) {
		if (!this.vale) {
			this.picar(p, s);
		} else if (!s.hecho) {
			s.hecho = true;
			Juegos.sonar(p.j, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 1.6F);
		}
	}

	private void picar(Jugador p, Suyo s) {
		s.picado = true;
		Juegos.sonar(p.j, SoundEvents.NOTE_BLOCK_BASS.value(), 1, 0.5F);
	}

	@Override
	void golpe(Jugador a, Jugador v) {
		Suyo s = this.van.get(a);
		if (this.orden == Orden.QUIETO && s != null) { // Para pegar hay que moverse. Y a quien está quieto no se le mueve.
			if (this.t - this.desde > LEER) {
				this.picar(a, s);
			}
			return;
		}
		if (this.orden == Orden.GOLPEA && s != null) {
			this.cumplir(a, s);
		}
		Vec3 mira = a.j.getLookAngle();
		empujar(v, mira.x, mira.z, 0.55, 0);
		this.nivel.playSound(null, v.j.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.3F);
	}

	private double entre(Jugador a, Jugador b) {
		return Math.hypot(a.j.getX() - b.j.getX(), a.j.getZ() - b.j.getZ());
	}

	/** Las parejas se hacen por cercanía: si son impares, alguien se queda sin la suya. */
	private Set<Jugador> emparejados(List<Jugador> l) {
		record Par(Jugador a, Jugador b, double d) {
		}
		List<Par> pares = new ArrayList<>();
		for (int i = 0; i < l.size(); i++) {
			for (int k = i + 1; k < l.size(); k++) {
				double d = this.entre(l.get(i), l.get(k));
				if (d <= CERCA) {
					pares.add(new Par(l.get(i), l.get(k), d));
				}
			}
		}
		pares.sort(Comparator.comparingDouble(Par::d));
		Set<Jugador> con = new HashSet<>();
		for (Par p : pares) {
			if (!con.contains(p.a) && !con.contains(p.b)) {
				con.add(p.a);
				con.add(p.b);
			}
		}
		return con;
	}

	private void juzgar() {
		List<Jugador> l = this.vivos();
		Set<Jugador> juntos = this.orden == Orden.PAREJAS ? this.emparejados(l) : Set.of();
		List<Jugador> fallan = new ArrayList<>();
		for (Jugador p : l) {
			Suyo s = this.van.get(p);
			boolean bien = s == null || switch (this.orden) {
				case QUIETO -> !s.picado;
				case PAREJAS -> juntos.contains(p);
				case SOLO -> l.stream().allMatch(q -> q == p || this.entre(p, q) > CERCA);
				default -> this.vale ? s.hecho : !s.picado;
			};
			if (!bien) {
				fallan.add(p);
				if (this.vale) {
					this.pican.remove(p);
				} else {
					this.pican.add(p);
				}
			}
		}
		boolean todos = fallan.size() == l.size() && this.jugaban() > 1;
		if (this.vale && this.jugaban() == 1 && fallan.isEmpty()) {
			this.cumplidas++;
		}
		for (Jugador p : l) {
			if (!fallan.contains(p)) {
				Juegos.titulo(p.j, "", this.vale ? "&a✔ Bien hecho" : "&a✔ No has picado", 0, 12, 4);
				Juegos.sonar(p.j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F, 1.8F);
				continue;
			}
			Juegos.titulo(p.j, this.vale ? "&c&l¡Mal!" : "&c&l¡Has picado!", todos ? "&fHabéis fallado todos: se repite" : this.vale ? "&fNo has cumplido la orden" : "&fEso no lo ha dicho Simón", 0, todos ? 30 : VUELO, 4);
			if (!todos) {
				this.vuelan.add(p);
				empujar(p, 0, 0, 0, 1.25);
				this.polvo(ParticleTypes.EXPLOSION, p.j.position(), 2, 0.3, 0.1, 0);
				this.polvo(ParticleTypes.CLOUD, p.j.position(), 14, 0.3, 0.1, 0.12);
			}
		}
		if (!fallan.isEmpty()) {
			this.suena(todos ? SoundEvents.VILLAGER_NO : SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8F);
		}
		if (!this.vuelan.isEmpty()) {
			this.cae = this.t + VUELO;
		}
		this.sigue = this.t + Math.max(PAUSA_MINIMA, PAUSA - this.ronda) + (fallan.isEmpty() ? 0 : 14);
		this.orden = null;
		this.avisar("", 0);
		this.hablar(false);
	}

	@Override
	boolean caido(ServerPlayer j) {
		if (j.getY() < this.suelo - 2 || this.lejos(j) > 20) { // Del plató no se cae nadie.
			Vec3 c = new Vec3(this.cx + 0.5, this.suelo + 1, 0.5);
			j.teleportTo(c.x, c.y, c.z);
		}
		return false;
	}

	@Override
	String linea(Jugador p) {
		Suyo s = this.orden == null || !p.vivo ? null : this.van.get(p);
		return s == null ? p.vivo ? "" : super.linea(p) : s.picado ? "&c✖ Has picado" : s.hecho && this.vale ? "&a✔ Hecho" : "";
	}

	@Override
	String frase(Jugador p) {
		return this.elegir(p, this.pican.contains(p) ? PICAN : TARDAN, new String[0]);
	}

	@Override
	String barra() {
		return this.jugaban() == 1 ? "&f" + this.tipo.nombre + " &7· &e" + this.cumplidas + (this.cumplidas == 1 ? " orden" : " órdenes") : super.barra();
	}

	@Override
	float queda() {
		return this.orden == null ? 1 : 1 - (float) (this.t - this.desde) / this.plazo;
	}

	@Override
	int marca() {
		return this.cumplidas;
	}

	@Override
	boolean acabada() {
		boolean sola = this.jugaban() == 1;
		return this.cae == 0 && (this.vivos().size() <= (sola ? 0 : 1) || !sola && this.t >= DURA && this.orden == null);
	}
}
