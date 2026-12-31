package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.red.SuenaPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/** Los instrumentos que se tocan nota a nota, tal y como suenan en este juego: los propios, al instante; los de los demás, según llega cada nota. */
final class VozMusical {
	private static final RandomSource AZAR = RandomSource.create();
	private static final Map<Integer, VozMusical> VOCES = new HashMap<>();

	private Sonido suena;
	private int nota = -1;
	private boolean otra;

	private VozMusical() {
	}

	static void recibir(SuenaPayload s) {
		Timbre t = Timbre.de(s.instrumento());
		if (t != null && t.vale(s.que(), s.n())) {
			tocar(s.quien(), t, s.que(), s.n(), s.volumen());
		}
	}

	/** Uno mismo, desde el teclado. */
	static void propia(Timbre t, byte que, int n) {
		if (Minecraft.getInstance().player != null) {
			tocar(Minecraft.getInstance().player.getId(), t, que, n, 1);
		}
	}

	private static void tocar(int quien, Timbre t, byte que, int n, float volumen) {
		Minecraft m = Minecraft.getInstance();
		Entity e = m.level == null ? null : m.level.getEntity(quien);
		if (e == null) {
			return;
		}
		VOCES.values().removeIf(v -> v.suena == null || v.suena.isStopped() || !m.getSoundManager().isActive(v.suena));
		VozMusical v = VOCES.computeIfAbsent(quien, q -> new VozMusical());
		boolean sonaba = v.suena != null;
		if (sonaba) {
			v.suena.apagar();
		}
		String cual;
		int de = n;
		switch (que) {
			case Timbre.NOTA -> {
				v.otra = AZAR.nextInt(3) == 0 ? v.otra : !v.otra;
				cual = t.sonido(n, v.otra ? 'b' : 'a');
			}
			case Timbre.LIGADA -> cual = t.sonido(n, 'l');
			case Timbre.FRASE -> cual = t.frase(n);
			default -> {
				if (!sonaba || v.nota < 0) {
					VOCES.remove(quien);
					return;
				}
				de = v.nota;
				cual = t.sonido(de, 'c');
			}
		}
		boolean nota = que == Timbre.NOTA || que == Timbre.LIGADA;
		// Ninguna nota sale exactamente igual que la anterior.
		float tono = que == Timbre.FRASE ? 1 : t.tono(de) * (.9985F + .003F * AZAR.nextFloat());
		v.suena = new Sonido(cual, e, volumen * (nota ? .9F + .1F * AZAR.nextFloat() : 1), tono);
		v.nota = nota ? n : -1;
		m.getSoundManager().play(v.suena);
	}

	/** Sigue a quien toca, y se apaga deprisa en vez de cortarse. */
	private static final class Sonido extends AbstractTickableSoundInstance {
		private final Entity quien;
		private boolean apaga;

		Sonido(String cual, Entity quien, float volumen, float tono) {
			super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, cual)), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
			this.quien = quien;
			this.volume = volumen;
			this.pitch = tono;
			if (quien == Minecraft.getInstance().player) {
				this.relative = true;
				this.attenuation = SoundInstance.Attenuation.NONE;
				this.volume = Math.min(1, volumen);
			} else {
				this.seguir();
			}
		}

		void apagar() {
			this.apaga = true;
			// Los volúmenes de más de 1 solo alargan el alcance: sin esto, el primer paso no se notaría.
			this.volume = Math.min(1, this.volume) * .7F;
		}

		private void seguir() {
			this.x = this.quien.getX();
			this.y = this.quien.getEyeY();
			this.z = this.quien.getZ();
		}

		@Override
		public void tick() {
			if (this.quien.isRemoved()) {
				this.apaga = true;
			}
			if (this.apaga) {
				this.volume *= .4F;
				if (this.volume < .02F) {
					this.stop();
				}
			}
			if (!this.relative) {
				this.seguir();
			}
		}
	}
}
