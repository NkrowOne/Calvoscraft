package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Brocha gorda: dos equipos pintan el retrato de un rockero, y gana el que más lienzo cubra. Andar pinta lo blanco; lo del otro equipo solo se tapa a bolazos. */
final class Brocha extends Partida {
	private static final int DURA = 100 * 20, FINAL = 15 * 20;
	/** El radio de una mancha, y el de un bote al reventar. */
	private static final double MANCHA = 1.9, MANCHA_MAXIMA = 3, BOTE = 5.2;
	private static final int RITMO = 8, RITMO_FINAL = 4;
	private static final int CADA_BOTE = 20 * 20;
	private static final int LADO = 20;
	private static final int NADIE = -1, NO = -2;

	private enum Equipo {
		NARANJA("Naranja", "&6", 0xF9801D), CELESTE("Celeste", "&b", 0x3AB3DA);

		final String nombre, letra;
		final int color;

		Equipo(String nombre, String letra, int color) {
			this.nombre = nombre;
			this.letra = letra;
			this.color = color;
		}

		BlockState bloque() {
			return (this == NARANJA ? Blocks.CONCRETE.orange() : Blocks.CONCRETE.lightBlue()).defaultBlockState();
		}

		Equipo otro() {
			return this == NARANJA ? CELESTE : NARANJA;
		}
	}

	/** De quién es cada casilla del lienzo: la de un equipo, blanca o de las que no se pintan. */
	private final int[][] casillas = new int[LADO * 2][LADO * 2];
	private final int[] pintado = new int[2];
	private int total = 1;
	private final Map<Jugador, Equipo> equipos = new HashMap<>();
	/** Sobre qué suelo está cada uno, para no repetirle los efectos. */
	private final Map<Jugador, Integer> pisa = new HashMap<>();
	private final Map<Jugador, Integer> lanza = new HashMap<>();
	private BlockPos bote;
	private int siguiente = CADA_BOTE / 2;

	Brocha(ServerLevel nivel) {
		super(Tipo.BROCHA, nivel);
	}

	@Override
	boolean equipos() {
		return true;
	}

	/** Cada equipo, en un lado; {@link Juegos} los baraja antes. */
	@Override
	Vec3 salida(int i, int n) {
		double a = (i % 2 == 0 ? Math.PI : 0) + (n < 3 ? 0 : ((i / 2 + 0.5) / ((n + 1) / 2) - 0.5) * 2.2), r = 15.5;
		return new Vec3(this.cx + 0.5 + Math.cos(a) * r, this.suelo + 1, 0.5 + Math.sin(a) * r);
	}

	@Override
	ItemStack arma() {
		return objeto(Items.SNOWBALL, "&fBola de pintura", "&7Lánzala para pintar. También puedes golpear para empujar");
	}

	@Override
	void equipar(Jugador p) {
		Equipo e = this.equipos.computeIfAbsent(p, k -> Equipo.values()[this.equipos.size() % 2]);
		ItemStack i = this.arma();
		if (!Bedrock.es(p.j)) { // En Bedrock solo se lanza lo que ya se lanza de por sí.
			ItemStack tinte = objeto(e == Equipo.NARANJA ? Items.DYE.orange() : Items.DYE.lightBlue(), e.letra + "Bola de pintura", "&7Lánzala para pintar. También puedes golpear para empujar");
			i = tinte;
		}
		i.setCount(16);
		p.j.getInventory().setItem(0, i);
		Item[] ropa = {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
		EquipmentSlot[] sitios = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int k = 0; k < ropa.length; k++) {
			ItemStack x = objeto(ropa[k], e.letra + "Mono de pintor", "&7Equipo " + e.nombre.toLowerCase(java.util.Locale.ROOT));
			x.set(DataComponents.DYED_COLOR, new DyedItemColor(e.color));
			p.j.setItemSlot(sitios[k], x);
		}
	}

	@Override
	void preparar() {
		int n = 0;
		for (int x = -LADO; x < LADO; x++) {
			for (int z = -LADO; z < LADO; z++) {
				BlockPos p = this.casilla(x, z);
				boolean libre = this.nivel.getBlockState(p).is(Blocks.CONCRETE.white()) && this.nivel.getBlockState(p.above()).isAir();
				this.casillas[x + LADO][z + LADO] = libre ? NADIE : NO;
				n += libre ? 1 : 0;
			}
		}
		this.total = Math.max(1, n);
		this.equipos.forEach((p, e) -> {
			Juegos.titulo(p.j, "", e.letra + "&lEquipo " + e.nombre.toLowerCase(java.util.Locale.ROOT), 5, 35, 5);
			p.j.sendSystemMessage(Texto.de("&fVas con el equipo " + e.letra + e.nombre.toLowerCase(java.util.Locale.ROOT) + "&f. Camina para pintar lo blanco. Lanza pintura para cubrir la del otro equipo."));
		});
	}

	private BlockPos casilla(int x, int z) {
		return new BlockPos(this.cx + x, this.suelo, z);
	}

	private List<Jugador> suyos(Equipo e) {
		return this.vivos().stream().filter(p -> this.equipos.get(p) == e).toList();
	}

	private int de(int x, int z) {
		return x < -LADO || z < -LADO || x >= LADO || z >= LADO ? NO : this.casillas[x + LADO][z + LADO];
	}

	private boolean pintar(int x, int z, Equipo e) {
		int antes = this.de(x, z);
		if (antes == NO || antes == e.ordinal()) {
			return false;
		}
		if (antes != NADIE) {
			this.pintado[antes]--;
		}
		this.pintado[e.ordinal()]++;
		this.casillas[x + LADO][z + LADO] = e.ordinal();
		this.nivel.setBlock(this.casilla(x, z), e.bloque(), Block.UPDATE_CLIENTS);
		return true;
	}

	private void manchar(double x, double z, double r, Equipo e) {
		double px = x - this.cx;
		for (int a = Mth.floor(px - r); a <= Mth.floor(px + r); a++) {
			for (int b = Mth.floor(z - r); b <= Mth.floor(z + r); b++) {
				if (Math.hypot(a + 0.5 - px, b + 0.5 - z) <= r) {
					this.pintar(a, b, e);
				}
			}
		}
		this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, e.bloque()), new Vec3(x, this.suelo + 1.2, z), (int) (r * 8), r * 0.4, 0.15, 0.08);
	}

	/** El equipo con menos gente pinta manchas más grandes. */
	private double mancha(Equipo e) {
		double k = (double) this.suyos(e.otro()).size() / Math.max(1, this.suyos(e).size());
		return Math.min(MANCHA_MAXIMA, MANCHA * Math.sqrt(Math.max(1, k)));
	}

	@Override
	void tick() {
		for (Jugador p : this.vivos()) {
			Equipo e = this.equipos.get(p);
			if (!p.j.onGround() || p.j.getY() > this.suelo + 1.2) {
				continue;
			}
			for (double dx = -0.3; dx < 0.4; dx += 0.6) {
				for (double dz = -0.3; dz < 0.4; dz += 0.6) {
					int x = Mth.floor(p.j.getX() + dx) - this.cx, z = Mth.floor(p.j.getZ() + dz);
					if (this.de(x, z) == NADIE) {
						this.pintar(x, z, e);
					}
				}
			}
			this.resbalar(p, e, this.de(Mth.floor(p.j.getX()) - this.cx, Mth.floor(p.j.getZ())));
		}
		if (this.t == this.siguiente) {
			this.servir();
		}
		if (this.bote != null) {
			if (this.t % 4 == 0) {
				for (Equipo e : Equipo.values()) {
					ParticleOptions que = new DustParticleOptions(e.color, 1.6F);
					this.polvo(que, Vec3.atBottomCenterOf(this.bote).add(0, 2.4, 0), 4, 0.15, 0.9, 0);
				}
			}
			for (Jugador p : this.vivos()) {
				if (this.bote != null && this.cerca(p.j.getX(), p.j.getZ(), 1.5) && p.j.getY() < this.suelo + 3) {
					this.reventar(p);
				}
			}
		}
		if (this.t == DURA - FINAL) {
			this.avisar("&e&l¡Últimos 15 segundos! &fLanzas el doble de rápido", 50);
			this.suena(SoundEvents.BELL_BLOCK, 1.2F);
		} else if (this.t > DURA - 100 && this.t % 20 == 0) {
			this.suena(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F);
		}
	}

	/** Sobre lo suyo se corre; sobre lo del otro, se pega la suela. */
	private void resbalar(Jugador p, Equipo e, int suelo) {
		int como = suelo == e.ordinal() ? 1 : suelo == e.otro().ordinal() ? 2 : 0;
		if (this.pisa.getOrDefault(p, 0) == como) {
			return;
		}
		this.pisa.put(p, como);
		p.j.removeEffect(MobEffects.SPEED);
		p.j.removeEffect(MobEffects.SLOWNESS);
		if (como > 0) {
			p.j.addEffect(new MobEffectInstance(como == 1 ? MobEffects.SPEED : MobEffects.SLOWNESS, DURA, como == 1 ? 1 : 2, false, false));
		}
	}

	// --- El bote de pintura -----------------------------------------------------------------------------

	private boolean cerca(double x, double z, double r) {
		return Math.hypot(x - this.bote.getX() - 0.5, z - this.bote.getZ() - 0.5) < r;
	}

	private void servir() {
		for (int k = 0; k < 40; k++) {
			double a = this.azar.nextDouble() * Math.PI * 2, r = Math.sqrt(this.azar.nextDouble()) * 14;
			int x = Mth.floor(Math.cos(a) * r), z = Mth.floor(Math.sin(a) * r);
			BlockPos p = this.casilla(x, z).above();
			if (this.de(x, z) != NO && this.vivos().stream().allMatch(q -> Math.hypot(q.j.getX() - p.getX() - 0.5, q.j.getZ() - z - 0.5) > 4)) {
				this.bote = p;
				this.nivel.setBlock(p, Blocks.CAULDRON.defaultBlockState(), Block.UPDATE_CLIENTS);
				this.avisar("&d&l¡Un bote de pintura! &fTócalo o dale con una bola", 60);
				this.suena(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5F);
				this.siguiente = -1;
				return;
			}
		}
		this.siguiente = this.t + 20;
	}

	private void reventar(Jugador p) {
		Equipo e = this.equipos.get(p);
		Vec3 c = Vec3.atBottomCenterOf(this.bote);
		this.nivel.setBlock(this.bote, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		this.bote = null;
		this.siguiente = this.t + CADA_BOTE;
		this.manchar(c.x, c.z, BOTE, e);
		this.polvo(ParticleTypes.EXPLOSION, c.add(0, 1, 0), 4, 1.2, 0.4, 0);
		this.suena(SoundEvents.GENERIC_EXPLODE.value(), 1.5F);
		this.avisar(e.letra + p.nombre() + " &fha reventado el bote", 40);
		for (Jugador otro : this.suyos(e.otro())) {
			if (Math.hypot(otro.j.getX() - c.x, otro.j.getZ() - c.z) < BOTE) {
				empujar(otro, otro.j.getX() - c.x, otro.j.getZ() - c.z, 0.9, 0.45);
			}
		}
	}

	// --- Lanzar y golpear ---------------------------------------------------------------------------------

	@Override
	boolean usar(Jugador p, ItemStack que) {
		if (!que.is(Items.SNOWBALL) && !que.is(Items.DYE.orange()) && !que.is(Items.DYE.lightBlue())) {
			return false;
		}
		if (this.t >= this.lanza.getOrDefault(p, 0)) {
			this.lanza.put(p, this.t + (this.t > DURA - FINAL ? RITMO_FINAL : RITMO));
			Snowball bola = new Snowball(this.nivel, p.j, new ItemStack(this.equipos.get(p) == Equipo.NARANJA ? Items.DYE.orange() : Items.DYE.lightBlue()));
			bola.shootFromRotation(p.j, p.j.getXRot(), p.j.getYRot(), 0, 1.25F, 1);
			this.nivel.addFreshEntity(bola);
			this.nivel.playSound(null, p.j.blockPosition(), SoundEvents.SLIME_JUMP_SMALL, SoundSource.PLAYERS, 0.5F, 1.4F);
		}
		p.j.inventoryMenu.sendAllDataToRemote(); // Su juego puede haber gastado una.
		return true;
	}

	@Override
	void diana(Jugador a, Jugador v, Vec3 donde, Vec3 iba) {
		Equipo e = this.equipos.get(a);
		if (this.bote != null && this.cerca(donde.x, donde.z, 1.3) && donde.y < this.suelo + 3) {
			this.reventar(a);
			return;
		}
		Vec3 c = v == null ? donde : v.j.position();
		if (c.y < this.suelo - 1 || this.lejos(c) > LADO) {
			return;
		}
		this.manchar(c.x, c.z, this.mancha(e), e);
		this.nivel.playSound(null, BlockPos.containing(c), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 0.8F, 1.1F);
		if (v != null && this.equipos.get(v) != e) {
			empujar(v, iba.x, iba.z, 0.4, 0.25);
		}
	}

	private double lejos(Vec3 p) {
		return Math.hypot(p.x - this.cx - 0.5, p.z - 0.5);
	}

	@Override
	void golpe(Jugador a, Jugador v) {
		if (this.equipos.get(a) == this.equipos.get(v)) {
			return;
		}
		Vec3 mira = a.j.getLookAngle();
		empujar(v, mira.x, mira.z, 0.8, 0.35);
		this.manchar(v.j.getX(), v.j.getZ(), MANCHA, this.equipos.get(a));
		this.nivel.playSound(null, v.j.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.8F, 1.1F);
	}

	// --- Reglas -------------------------------------------------------------------------------------------

	@Override
	boolean caido(ServerPlayer j) {
		if (j.getY() < this.suelo - 1.5 || this.lejos(j) > 20.5) { // Del cuadro no se cae nadie.
			j.teleportTo(this.cx + 0.5, this.suelo + 1, 0.5);
		}
		return false;
	}

	/** De cada cien casillas, cuántas son suyas. */
	private int cubre(Equipo e) {
		return Math.round(100F * this.pintado[e.ordinal()] / this.total);
	}

	@Override
	String linea(Jugador p) {
		String que = super.linea(p);
		Equipo e = this.equipos.get(p);
		return !que.isEmpty() || e == null || !p.vivo ? que : e.letra + "Equipo " + e.nombre.toLowerCase(java.util.Locale.ROOT) + " &7· &fQuedan &e" + Math.max(0, (DURA - this.t + 19) / 20) + " s";
	}

	@Override
	String barra() {
		return "&6&lNaranja " + this.cubre(Equipo.NARANJA) + " &7· &b&l" + this.cubre(Equipo.CELESTE) + " Celeste";
	}

	@Override
	String frase(Jugador p) {
		return "";
	}

	@Override
	float queda() {
		return 1 - (float) this.t / DURA;
	}

	@Override
	boolean acabada() {
		return this.t >= DURA || this.suyos(Equipo.NARANJA).isEmpty() || this.suyos(Equipo.CELESTE).isEmpty();
	}

	/** El que ha ganado, o null si empatan. */
	private Equipo primero() {
		for (Equipo e : Equipo.values()) {
			if (this.suyos(e.otro()).isEmpty()) {
				return e;
			}
		}
		int n = this.pintado[0] - this.pintado[1];
		return n == 0 ? null : n > 0 ? Equipo.NARANJA : Equipo.CELESTE;
	}

	@Override
	List<Jugador> ganan() {
		Equipo e = this.primero();
		return e == null ? this.vivos() : this.suyos(e);
	}

	@Override
	String resultado() {
		Equipo e = this.primero();
		return e == null ? "&f&l¡Empate!" : e.letra + "&lGana " + e.nombre.toLowerCase(java.util.Locale.ROOT);
	}

	@Override
	String tanteo() {
		int a = this.cubre(Equipo.NARANJA), b = this.cubre(Equipo.CELESTE);
		// Por una sola casilla, los dos números pueden salir iguales.
		return "&6" + (a == b ? this.pintado[0] : a) + " &fa &b" + (a == b ? this.pintado[1] : b);
	}

	@Override
	void rematar() {
		this.vivos().forEach(p -> {
			p.j.removeEffect(MobEffects.SPEED);
			p.j.removeEffect(MobEffects.SLOWNESS);
		});
		Equipo e = this.primero();
		if (e != null) {
			this.polvo(new DustParticleOptions(e.color, 3), new Vec3(this.cx + 0.5, this.suelo + 3, 0.5), 300, 8, 1.5, 0);
		}
	}

	/** El bote no es del escenario: si se queda, sigue ahí en la partida siguiente. */
	@Override
	void recoger() {
		if (this.bote != null) {
			this.nivel.setBlock(this.bote, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			this.bote = null;
		}
	}
}
