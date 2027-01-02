package gg.calvos.craft.cliente;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * La cámara mientras se toca una canción: delante de quien toca, como en un concierto. Con la guitarra, baja, para que el mástil ({@link Mastil}) parezca salir de sus pies; con los demás
 * instrumentos, más cerca, y el ratón la lleva de lado a lado. Si echa a andar, pasa detrás, para que vea por dónde va, y vuelve cuando se para.
 * F5 la cambia como siempre, y la próxima canción empieza como se haya dejado. Si no hay sitio delante, se ve desde los ojos. No se mueve con la trompeta, la guitarra
 * española ni el tambor, ni en las canciones que se tocan entre varios, para que se vea a los demás: se queda la vista que haya.
 */
public final class Plano {
	/** Dónde está la cámara y hacia dónde mira, en grados. */
	public record Vista(Vec3 desde, float gira, float baja) {
	}

	/** Lo que abarca la imagen, en grados; y, en bloques, lo lejos que se pone con una guitarra, con los demás y al andar, y lo que sube por cada uno que se aleja. */
	private static final float ABARCA = 66, LEJOS = 4.9F, JUNTO = 3.3F, DETRAS = 3.9F, SUBE = .2F;
	/** Con los demás instrumentos: la altura del pecho, en bloques, y dónde queda en la imagen, de -1, abajo, a 1, arriba. Al andar, desde qué altura se ve, a qué altura se mira y dónde queda. */
	private static final float PECHO = 1.2F, CENTRO = .2F, ALTO = 2.35F, MIRA = 1.35F, ANDANDO = -.05F;
	/** Hasta dónde la lleva el ratón hacia cada lado, en grados, y cuánto por cada uno que giraría la vista. */
	private static final float RONDA = 75, LLEVA = .8F;
	/** En milésimas: lo que hay que andar para que pase detrás y lo que hay que estar quieto para que vuelva. */
	private static final int ECHA = 250, PARA = 1500;
	/** Lo más cerca que puede quedar, y lo que se separa de una pared. */
	private static final float CERCA = 2.2F, PARED = .3F;
	/** Tapa a quien toca cualquiera que esté a menos de estos bloques de la cámara o de la línea que va de ella hasta él. */
	private static final double ENCIMA = 2.5, DELANTE = .8;
	/** Desde qué lados se puede ver, en grados: se elige el primero en el que cabe. */
	private static final int[] LADOS = {0, 25, -25, 50, -50, 80, -80, 110, -110};

	private static boolean va, desdeLosOjos;
	private static CameraType antes = CameraType.FIRST_PERSON;
	private static float lado, cabe, golpe;
	/** Hacia dónde la lleva el ratón y por dónde va, en grados, y cuánto ha pasado detrás, de 0 a 1. */
	private static float quiere, ronda, vuelta;
	private static int arde;
	private static long empezo, acabo, visto, quieto, andando;
	/** Desde dónde se ve ahora. */
	private static Vec3 ojo = Vec3.ZERO;

	private Plano() {
	}

	static void tic(Minecraft mc) {
		LocalPlayer yo = mc.player;
		long ahora = Solista.ahora();
		boolean toca = yo != null && Solista.enCancion() && Solista.seVeDelante();
		if (toca) {
			acabo = ahora;
		}
		if (yo != null && yo.input.getMoveVector().lengthSquared() > .01F) {
			andando = ahora;
		} else {
			quieto = ahora;
		}
		boolean debe = toca || va && yo != null && Solista.cancionAcabada() && ahora - acabo < Repaso.SE_VE && !camina();
		if (debe && !va) {
			empezar(mc, yo);
		} else if (!debe && va) {
			acabar(mc);
		}
		if (arde > 0 && yo != null) {
			arder(yo);
		}
	}

	private static void empezar(Minecraft mc, LocalPlayer yo) {
		va = true;
		empezo = Solista.ahora();
		antes = mc.options.getCameraType();
		golpe = quiere = ronda = vuelta = 0;
		colocar(yo);
		if (!desdeLosOjos && cabe > CERCA) {
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		}
	}

	/** Por qué lado se le ve mejor. */
	private static void colocar(LocalPlayer yo) {
		cabe = 0;
		for (int l : LADOS) {
			float d = caben(yo, yo.position(), yo.getYRot() + l, lejos() + .6F, 0);
			if (d > cabe + .4F) {
				cabe = d;
				lado = l;
			}
		}
	}

	private static float lejos() {
		return Solista.conRiff() ? LEJOS : JUNTO;
	}

	private static void acabar(Minecraft mc) {
		va = false;
		CameraType queda = mc.options.getCameraType();
		if (cabe > CERCA) {
			desdeLosOjos = queda.isFirstPerson();
		}
		if (queda == CameraType.THIRD_PERSON_FRONT) {
			mc.options.setCameraType(antes);
		}
	}

	/** Si se está viendo así. */
	static boolean deConcierto() {
		return va && Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_FRONT;
	}

	/** Si va andando: entonces, el ratón vuelve a decir hacia dónde. */
	static boolean camina() {
		long ahora = Solista.ahora();
		return ahora - andando < (vuelta > .5F ? PARA : 120) && (vuelta > .5F || andando - quieto > ECHA);
	}

	/** El ratón la lleva de lado a lado. @param gira lo que giraría la vista, en grados */
	static void llevar(float gira) {
		quiere = Math.clamp(quiere + gira * LLEVA, -RONDA, RONDA);
	}

	private static Vec3 hacia(float gira) {
		return new Vec3(-Mth.sin(gira * Mth.DEG_TO_RAD), 0, Mth.cos(gira * Mth.DEG_TO_RAD));
	}

	/** A qué altura va cuando está a esa distancia. @param k cuánto ha pasado detrás */
	private static float altura(float d, float k) {
		return Mth.lerp(k, d * SUBE, ALTO);
	}

	/** Hasta dónde se puede alejar la cámara por ese lado sin meterse en una pared. */
	private static float caben(Entity quien, Vec3 pies, float gira, float quiere, float k) {
		Vec3 pecho = pies.add(0, PECHO, 0), fin = pies.add(hacia(gira).scale(quiere + PARED)).add(0, altura(quiere, k), 0);
		HitResult h = quien.level().clip(new ClipContext(pecho, fin, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, quien));
		return h.getType() == HitResult.Type.MISS ? quiere : Math.min(quiere, (float) h.getLocation().subtract(pecho).horizontalDistance() - PARED);
	}

	/** Cuánto hay que bajar la vista para que lo que está a esa altura y a esa distancia quede ahí en la imagen. @param donde de -1, abajo, a 1, arriba */
	private static float baja(float altura, float d, float donde) {
		return (float) Math.toDegrees(Math.atan(donde * Math.tan(Math.toRadians(ABARCA / 2))) - Math.atan(altura / d));
	}

	/** @return null si se ve como siempre */
	public static Vista vista(Entity quien, float tic) {
		if (!deConcierto() || !(quien instanceof LocalPlayer yo)) {
			return null;
		}
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - visto) / 1000F, 0, .1F), hace = (ahora - empezo) / 1000F;
		visto = ahora;
		golpe -= golpe * Math.min(1, dt * 7);
		boolean detras = vuelta > .5F;
		vuelta += ((camina() ? 1 : 0) - vuelta) * Math.min(1, dt * 3.2F);
		if (detras && vuelta <= .5F) {
			// Se ha parado en otro sitio: puede que ahora se le vea mejor por otro lado.
			colocar(yo);
			quiere = ronda = 0;
		}
		ronda += (quiere - ronda) * Math.min(1, dt * 5);
		// Entra desde lejos, se queda cerca y se mece muy despacio.
		float k = Luces.suave(vuelta), llega = Luces.suave(hace / 4.4F), rodea = lado + ronda;
		float gira = quien.getViewYRot(tic) + (rodea + (1 - llega) * 16 + 8 * Mth.sin(hace * .27F)) * (1 - k) + (rodea < 0 ? -180 : 180) * k;
		float d = Mth.lerp(k, lejos() * (1 + .34F * (1 - llega) + .035F * Mth.sin(hace * .41F)), DETRAS) * (1 - .022F * golpe);
		Vec3 pies = quien.getPosition(tic);
		d = Math.max(.8F, caben(quien, pies, gira, d, k));
		// El mástil se pierde donde el suelo: a la altura del horizonte. Los demás tienen la partitura debajo, y quien toca queda por encima.
		float h = altura(d, k), delante = Solista.conRiff() ? baja(0, d, 1 - 2 * Mastil.horizonte()) : baja(PECHO - h, d, CENTRO);
		ojo = pies.add(hacia(gira).scale(d)).add(0, h, 0);
		return new Vista(ojo, gira + 180, Mth.lerp(k, delante, baja(MIRA - h, d, ANDANDO)));
	}

	/** Si esa persona le quita la vista a la cámara. Pasa con quien se acerca de frente a escuchar: mientras dura la canción, no se dibuja. */
	public static boolean tapa(Player otro) {
		LocalPlayer yo = Minecraft.getInstance().player;
		if (otro == yo || !deConcierto()) {
			return false;
		}
		Vec3 hasta = yo.position().subtract(ojo).multiply(1, 0, 1), suyo = otro.position().subtract(ojo).multiply(1, 0, 1);
		double largo = hasta.length(), va = suyo.dot(hasta) / largo;
		return suyo.length() < ENCIMA || va > 0 && va < largo - 1 && suyo.subtract(hasta.scale(va / largo)).length() < DELANTE;
	}

	/** Lo que abarca la imagen mientras dura. */
	public static float abarca(float suyo) {
		return deConcierto() ? ABARCA : suyo;
	}

	/** Un acierto: la cámara lo acusa, muy poco. */
	static void golpe(float cuanto) {
		golpe = Math.max(golpe, cuanto);
	}

	/** Dos llamaradas detrás de quien toca, para celebrar. Solo las ve él. @param tics lo que duran */
	static void fuego(int tics) {
		arde = deConcierto() ? tics : 0;
	}

	private static void arder(LocalPlayer yo) {
		arde--;
		RandomSource azar = yo.getRandom();
		Vec3 delante = hacia(yo.getYRot() + lado), derecha = new Vec3(-delante.z, 0, delante.x);
		for (int l = -1; l <= 1; l += 2) {
			Vec3 p = yo.position().add(derecha.scale(1.9 * l)).add(delante.scale(-1.2));
			for (int i = 0; i < 9; i++) {
				yo.level().addParticle(ParticleTypes.FLAME, p.x + azar.nextGaussian() * .05, p.y + .05, p.z + azar.nextGaussian() * .05, azar.nextGaussian() * .014, .1 + azar.nextFloat() * .17, azar.nextGaussian() * .014);
			}
			for (int i = 0; i < 4; i++) {
				yo.level().addParticle(ParticleTypes.SMALL_FLAME, p.x + azar.nextGaussian() * .09, p.y + .05, p.z + azar.nextGaussian() * .09, azar.nextGaussian() * .05, .14 + azar.nextFloat() * .2, azar.nextGaussian() * .05);
			}
		}
	}
}
