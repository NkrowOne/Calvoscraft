package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Una escultura que se mueve por el mundo sin ser un bloque: la misma para Java y para Bedrock. No se guarda con el mundo. La usan los juguetes (juego/Suelto.java). */
public final class Maqueta {
	private static final Brightness PLENA = new Brightness(15, 15);

	private final Adorno.Figura java;
	private final FigurasBedrock.Ancla bedrock;
	private double masAlta;
	private float girada;

	/**
	 * @param modelo el de Java, sin el prefijo del mod @param enBedrock el suyo (ver obras() en generar_bedrock.py), o null si allí no se dibuja
	 * @param tics lo que tarda el cliente en llevarla de un sitio al siguiente
	 */
	public Maqueta(ServerLevel nivel, String modelo, String enBedrock, Vec3 p, float rumbo, float cabeceo, Transformation forma, int tics) {
		this.java = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
		this.java.mover(forma, 0);
		this.java.setPosRotInterpolationDuration(tics);
		this.java.setViewRange(2);
		this.java.setPos(p);
		this.java.setYRot(rumbo);
		this.java.setXRot(cabeceo);
		Vida.pasajera(nivel, this.java);
		this.bedrock = enBedrock == null ? null : new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(enBedrock)).con("giro", Mth.wrapDegrees(rumbo)).poner(p.x, p.y, p.z);
		if (this.bedrock != null && cabeceo != 0) {
			this.bedrock.con("cabeceo", cabeceo); // Solo lo tienen las de los juguetes.
		}
	}

	/** Con luz propia: focos, rayos y suelos de discoteca. */
	public Maqueta encendida() {
		this.java.setBrightnessOverride(PLENA);
		return this;
	}

	/** Gira hacia quien la mira, sin inclinarse. */
	public Maqueta deFrente() {
		this.java.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		return this;
	}

	public void ir(Vec3 p, float rumbo, float cabeceo) {
		this.java.setPos(p);
		this.java.setYRot(rumbo);
		this.java.setXRot(cabeceo);
		if (this.bedrock != null) {
			this.bedrock.mover(p.x, p.y + this.masAlta, p.z);
			this.bedrock.con("giro", Mth.wrapDegrees(rumbo + this.girada));
			this.bedrock.con("cabeceo", cabeceo);
		}
	}

	/** Solo en Java: gira, crece o se aplasta en esos tics. */
	public void forma(Transformation nueva, int tics) {
		this.java.mover(nueva, tics);
	}

	/** Lo que en Java sube y gira con {@link #forma}, para Bedrock: cuenta desde el siguiente {@link #ir}. */
	public Maqueta enBedrock(double masAlta, float girada) {
		this.masAlta = masAlta;
		this.girada = girada;
		return this;
	}

	public void modelo(String modelo, String enBedrock) {
		this.java.modelo(modelo);
		if (this.bedrock != null) {
			this.bedrock.con("cual", FigurasBedrock.obra(enBedrock));
		}
	}

	/** Lo que ve cada uno, para que un sonido salga de ella o para montarse. */
	public Entity para(ServerPlayer j) {
		return Adorno.esBedrock(j) && this.bedrock != null ? this.bedrock : this.java;
	}

	/** Si se ha descargado su zona. */
	public boolean perdida() {
		return this.java.isRemoved();
	}

	public void quitar() {
		this.java.discard();
		if (this.bedrock != null) {
			this.bedrock.discard();
		}
	}

	public static Transformation forma(float x, float y, float z, Quaternionf giro, float ancho, float alto, float fondo) {
		return Adorno.forma(x, y, z, giro, ancho, alto, fondo);
	}

	public static Transformation forma(Quaternionf giro, float escala) {
		return Adorno.forma(0, 0, 0, giro, escala);
	}

	// --- Lo que las acompaña ------------------------------------------------------------------------------------------

	/** Una zona invisible a la que se le puede hacer clic. */
	public static Entity zona(ServerLevel nivel, Vec3 p, float ancho, float alto, String etiqueta, Predicate<ServerPlayer> ve) {
		Entity e = new Adorno.Zona(nivel, ancho, alto, etiqueta, ve);
		e.setPos(p);
		Vida.pasajera(nivel, e);
		return e;
	}

	/** Un asiento invisible, para quien no puede montarse en una maqueta: en Bedrock no se va sentado en ellas. */
	public static Entity asiento(ServerLevel nivel, Vec3 p) {
		Entity e = Vida.deNbt(nivel, "{id:\"minecraft:armor_stand\",Invisible:1b,NoGravity:1b,Invulnerable:1b,Silent:1b,Marker:1b,Small:1b}");
		e.setPos(p);
		Vida.pasajera(nivel, e);
		return e;
	}

	/** Letras que flotan y miran a cada jugador. */
	public static Display.TextDisplay letrero(ServerLevel nivel, Component texto, Vec3 p, float escala, boolean conGraficos) {
		Adorno.Letrero l = new Adorno.Letrero(nivel, texto, 4000, 0, conGraficos ? Adorno::conGraficos : j -> !Adorno.conGraficos(j));
		l.setTransformation(new Transformation(new Vector3f(), null, new Vector3f(escala), null));
		l.setViewRange(8);
		l.setPos(p);
		Vida.pasajera(nivel, l);
		return l;
	}

	/** El otro cabo de un hilo que sale de la mano de un jugador. Lo dibuja el propio juego, que solo sabe atar criaturas: es una invisible que no hace nada. */
	public static final class Hilo extends Bat {
		public Hilo(ServerLevel nivel, Vec3 p, ServerPlayer de, String etiqueta) {
			super(EntityTypes.BAT, nivel);
			this.setNoAi(true);
			this.setSilent(true);
			this.setInvisible(true);
			this.setPermanentlyInvulnerable(true);
			this.setNoGravity(true);
			this.setPersistenceRequired();
			this.setResting(false);
			this.addTag(etiqueta);
			this.ir(p);
			Vida.pasajera(nivel, this);
			this.setLeashedTo(de, true);
		}

		public void ir(Vec3 p) {
			this.setPos(p.subtract(0, this.getEyeHeight(), 0));
		}

		@Override
		public void tick() {
		}

		@Override
		public boolean canHaveALeashAttachedTo(Entity e) {
			return e instanceof Player;
		}

		@Override
		public boolean canBeLeashed() {
			return false;
		}

		@Override
		public boolean isPickable() {
			return false;
		}

		@Override
		public boolean hurtServer(ServerLevel nivel, DamageSource por, float cuanto) {
			return false;
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}

		/** Sin soltar una cuerda. */
		public void quitar() {
			this.removeLeash();
			this.discard();
		}
	}
}
