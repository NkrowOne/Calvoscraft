package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Contrarreloj;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que se ve de las contrarreloj ({@link Contrarreloj}): los aros, que solo existen durante una carrera y solo los ve quien corre, y los cronómetros de las salidas, que están siempre.
 * Los modelos los esculpe herramientas/esculpir_contrarreloj.py.
 */
public final class Aros {
	/** La de los cronómetros de las salidas. Detrás va la clave del recorrido. */
	public static final String ETIQUETA = "calvoscraft_crono_";
	private static final int FONDO = 0xD01E1A2C;
	private static final Brightness PLENA = new Brightness(15, 15), DIA = new Brightness(12, 15);
	/** Lo que mide el que viene después del siguiente, y los tics que tarda en crecer o en desaparecer. */
	private static final float LEJOS = 0.55F;
	private static final int CRECE = 6;
	/** Los puntos del círculo de partículas de quien juega sin el paquete de recursos. */
	private static final int PUNTOS = 22;
	private static final List<Vida.Pieza> SALIDAS = new ArrayList<>();

	/** Las piezas: su modelo, la escala a la que se esculpieron, lo que mide el hueco desde el centro y a qué altura del pie queda el centro. */
	public enum Pieza {
		ARO("juego/crono_aro", 1.35F, 1.6, 1.7, 0xFFC93C), IMPULSO("juego/crono_impulso", 1.5F / 0.54F, 1.8, 1.9, 0x35D0C8), FLOTADOR("juego/crono_flotador", 1.9F / 0.92F, 2.2, 1.3, 0xFF5A4D), META("juego/crono_meta", 1.6F, 2, 2, 0xFFFFFF);

		private final String modelo;
		private final float escala;
		private final double radio, alto;
		private final int color;

		Pieza(String modelo, float escala, double radio, double alto, int color) {
			this.modelo = modelo;
			this.escala = escala;
			this.radio = radio;
			this.alto = alto;
			this.color = color;
		}

		/** Lo que queda el centro por encima del pie. */
		public double alto() {
			return this.alto;
		}
	}

	/** Uno de los que ve quien corre. */
	public static final class Aro {
		private final ServerPlayer j;
		private final Pieza pieza;
		private final Vec3 centro;
		private final float giro;
		private Adorno.Figura java;
		private Entity bedrock;
		private int muere = -1;

		private Aro(ServerPlayer j, Pieza pieza, Vec3 pie, float giro) {
			this.j = j;
			this.pieza = pieza;
			this.centro = pie.add(0, pieza.alto, 0);
			this.giro = giro;
		}

		private Transformation forma(float cuanto) {
			return Adorno.forma(0, 0, 0, new Quaternionf().rotateY((float) Math.toRadians(-this.giro)), this.pieza.escala * cuanto);
		}

		/** El que toca ahora: a su tamaño, con luz y con un contorno que se ve a través de los edificios. */
		public void siguiente() {
			ServerLevel nivel = (ServerLevel) this.j.level();
			if (this.java != null) {
				this.java.setBrightnessOverride(PLENA);
				this.java.setGlowingTag(true);
				this.java.mover(this.forma(1), CRECE);
			} else if (Adorno.esBedrock(this.j) && this.bedrock == null) {
				this.bedrock = new FigurasBedrock.Ancla(nivel, "obra", q -> q == this.j).con("cual", FigurasBedrock.obra(this.pieza.modelo)).con("giro", this.giro).poner(this.centro.x, this.centro.y, this.centro.z);
			}
		}

		/** Ya ha pasado por él. */
		public void soltar() {
			if (this.java != null) {
				this.java.setGlowingTag(false);
				this.java.mover(this.forma(0.02F), CRECE);
				this.muere = CRECE + 1;
			} else {
				this.quitar();
			}
		}

		/** @return si ya no queda nada de él */
		public boolean tick(int t, boolean toca) {
			if (this.muere >= 0 && --this.muere < 0) {
				this.quitar();
				return true;
			}
			if (this.java == null && this.bedrock == null && !Adorno.esBedrock(this.j) && t % (toca ? 5 : 15) == 0) {
				this.dibujar(toca);
			}
			return false;
		}

		private void dibujar(boolean toca) {
			double a = Math.toRadians(this.giro), dx = Math.cos(a), dz = Math.sin(a), r = this.pieza.radio * (toca ? 1 : LEJOS);
			DustParticleOptions polvo = new DustParticleOptions(this.pieza.color, toca ? 1.8F : 1);
			for (int i = 0; i < PUNTOS; i++) {
				double b = 2 * Math.PI * i / PUNTOS, lado = Math.cos(b) * r;
				((ServerLevel) this.j.level()).sendParticles(this.j, polvo, true, true, this.centro.x + dx * lado, this.centro.y + Math.sin(b) * r, this.centro.z + dz * lado, 1, 0, 0, 0, 0);
			}
		}

		public void quitar() {
			if (this.java != null) {
				this.java.discard();
				this.java = null;
			}
			if (this.bedrock != null) {
				this.bedrock.discard();
				this.bedrock = null;
			}
			this.muere = 0;
		}
	}

	private Aros() {
	}

	/** Si los ve como figuras; si no, hay que dibujarle algo con polvo. */
	public static boolean ve(ServerPlayer j) {
		return Adorno.conGraficos(j) || Adorno.esBedrock(j);
	}

	/** Lo coloca solo para ese jugador, pequeño y sin contorno hasta que le toque. */
	public static Aro poner(ServerPlayer j, Pieza pieza, Vec3 pie, float giro) {
		Aro a = new Aro(j, pieza, pie, giro);
		if (Adorno.conGraficos(j)) {
			Predicate<ServerPlayer> suyo = q -> q == j;
			a.java = new Adorno.Figura((ServerLevel) j.level(), pieza.modelo, suyo);
			a.java.setBrightnessOverride(DIA);
			a.java.setGlowColorOverride(pieza.color);
			a.java.setViewRange(4);
			a.java.mover(a.forma(LEJOS), 0);
			a.java.setPos(a.centro);
			Vida.pasajera((ServerLevel) j.level(), a.java);
		}
		return a;
	}

	// --- Las salidas -----------------------------------------------------------------------------------------------

	static void preparar(ServerLevel nivel) {
		SALIDAS.clear();
		salidas(nivel);
	}

	/** Cuando alguien bate un récord: su nombre está en el cronómetro. */
	public static void renovar(ServerLevel nivel) {
		SALIDAS.forEach(Vida::quitar);
		SALIDAS.clear();
		salidas(nivel);
	}

	private static void salidas(ServerLevel nivel) {
		for (Contrarreloj.Cartel c : Contrarreloj.carteles()) {
			double x = c.en().x, y = c.en().y, z = c.en().z;
			SALIDAS.add(Vida.poner(x, y + 1.5, z, () -> {
				Adorno.Figura f = new Adorno.Figura(nivel, "juego/crono_salida", Adorno::conGraficos);
				f.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf().rotateY((float) Math.toRadians(-c.giro())), 1));
				f.setBrightnessOverride(DIA);
				return f;
			}));
			SALIDAS.add(Vida.poner(x, y + 1.5, z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("juego/crono_salida")).con("giro", c.giro())));
			SALIDAS.add(Vida.poner(x, y, z, () -> new Adorno.Zona(nivel, 1.7F, 2.9F, ETIQUETA + c.clave(), j -> true)));
			SALIDAS.add(Vida.poner(x, y + 3.05, z, () -> {
				Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel);
				t.setText(Texto.de(c.texto()));
				t.setLineWidth(1000);
				t.setBackgroundColor(FONDO);
				t.setFlags(Display.TextDisplay.FLAG_SHADOW);
				t.setBrightnessOverride(PLENA);
				t.setTransformation(new Transformation(null, null, new Vector3f(0.8F), null));
				t.setViewRange(0.6F);
				t.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
				return t;
			}));
		}
	}
}
