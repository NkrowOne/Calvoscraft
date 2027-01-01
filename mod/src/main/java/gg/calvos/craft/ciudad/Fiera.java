package gg.calvos.craft.ciudad;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/**
 * La figura de una criatura gigante de la noche de caza. La de verdad, invisible, es {@link gg.calvos.craft.juego.Presa}.
 * El Cerril es una {@link Criatura} con esqueleto. Las piezas, las medidas y las posturas de las otras dos salen de herramientas/generar_fieras.py, que hace los mismos movimientos para Bedrock.
 */
public final class Fiera {
	public enum Especie {
		ARANA("La Tejedora", 0xF2B43A, Items.SPIDER_EYE, null), JABALI("El Cerril", 0xE0785A, Items.PORKCHOP, "jabali"), TORTUGA("El Peñasco", 0x6FD6E0, Items.TURTLE_SCUTE, null);

		/** Lo que mide un devastador, que es quien le presta el cuerpo. */
		private static final float ANCHO = 1.95F, ALTO = 2.2F;
		public final String nombre;
		/** Los de su trofeo en «Mi colección». */
		public final int color;
		public final Item icono;
		public final String clave = this.name().toLowerCase(Locale.ROOT);
		/** La de {@link Criatura}, o nulo si es de las de generar_fieras.py. */
		private final String figura;
		private final Traza traza;

		Especie(String nombre, int color, Item icono, String figura) {
			this.nombre = nombre;
			this.color = color;
			this.icono = icono;
			this.figura = figura;
			this.traza = figura == null ? new Gson().fromJson(TRAZAS.get(this.clave), Traza.class) : null;
		}

		/** «Tejedora» */
		public String apodo() {
			return this.nombre.substring(3);
		}

		/** Su nombre dentro de una frase: «la Tejedora» o «al Cerril». @param tras la preposición de delante, «a» o «de», o nada */
		public String en(String tras) {
			boolean ella = this.nombre.startsWith("La ");
			return (tras.isEmpty() ? ella ? "la " : "el " : ella ? tras + " la " : tras + "l ") + this.apodo();
		}

		/** Lo que hay que ampliar ese cuerpo. */
		public float tamano() {
			return this.ancho() / ANCHO;
		}

		public float ancho() {
			return this.figura == null ? this.traza.ancho : Esqueleto.de(this.figura).ancho;
		}

		public float alto() {
			return ALTO * this.tamano();
		}

		/** Su nombre en el paquete de Bedrock. */
		public String tipo() {
			return this.figura == null ? "fiera_" + this.clave : this.figura;
		}

		/** Si es una {@link Criatura}. */
		public boolean entera() {
			return this.figura != null;
		}

		public static Especie de(String tipo) {
			return Arrays.stream(values()).filter(e -> e.tipo().equals(tipo)).findFirst().orElseThrow();
		}
	}

	/** Los seis primeros, en el orden de generar_fieras.py. Los otros son solo de las que tienen esqueleto: las demás, mientras tanto, hacen lo del segundo nombre. */
	public enum Gesto {
		NADA(null, 0), PREPARA("prepara", 1), ATACA("muerde", 2), MAREO("mareo", 3), ESCONDE("esconde", 4), MUERE("muere", 5), EMBISTE("embiste", 2), RUGE("ruge", 1);

		private final String nombre;
		private final int postura;

		Gesto(String nombre, int postura) {
			this.nombre = nombre;
			this.postura = postura;
		}
	}

	/** La cabeza del Cerril sale mucho del cuerpo que le presta el devastador: lo que le den en ella también le duele. */
	public static final class Cabeza extends Adorno.Zona {
		/** Lo que mide, a qué altura empieza y cuánto sale del centro. */
		private static final float ANCHO = 2.4F, ALTO = 2.9F, ALZA = 0.8F, SALE = 2.8F;
		public final LivingEntity de;

		private Cabeza(ServerLevel nivel, LivingEntity de) {
			super(nivel, ANCHO, ALTO, "cc_fiera", j -> true);
			this.de = de;
			this.seguir();
		}

		private void seguir() {
			double a = Math.toRadians(this.de.yBodyRot);
			this.setPos(this.de.getX() - Math.sin(a) * SALE, this.de.getY() + ALZA, this.de.getZ() + Math.cos(a) * SALE);
		}
	}

	private static final class Traza {
		float escala, ancho;
		List<Trozo> piezas;
		float[][] posturas;
	}

	/** Medidas en píxeles, con la cara hacia z negativa. @param eje dónde está la articulación; @param centro del dibujo, desde ella */
	private record Trozo(String modelo, String papel, float[] eje, float giro, float[] centro) {
	}

	/** El orden de cada postura. */
	private static final int ALZA = 0, HUNDE = 1, SUBE = 2, VUELCA = 3, TIEMBLA = 4, BRAZOS = 5, PLIEGA = 6, ENCOGE = 7;
	/** Lo que mete la cabeza la tortuga, y cuánto encoge. */
	private static final float ADENTRO_Y = -1, ADENTRO_Z = 13, MENGUA = 0.55F;
	private static final JsonObject TRAZAS = Boceto.json("fieras.json");
	private static final Predicate<ServerPlayer> JAVA = j -> !Adorno.esBedrock(j);
	private static final int CADA = 2, SUAVE = 3;

	private final Traza traza;
	private final boolean arana;
	/** Nula en las de generar_fieras.py. En las demás es todo lo que hay: ni piezas ni doble aparte. */
	private final Criatura criatura;
	private final Cabeza cabeza;
	private final List<Adorno.Figura> piezas = new ArrayList<>();
	private final FigurasBedrock.Doble deBedrock;
	private final float[] postura = new float[8];
	private Gesto gesto = Gesto.NADA;
	private float anda, fase;
	private int t;

	public Fiera(ServerLevel nivel, Especie cual, LivingEntity de) {
		this.traza = cual.traza;
		this.arana = cual == Especie.ARANA;
		// Es de fuera: de noche se ve como lo demás.
		this.criatura = cual.entera() ? new Criatura(nivel, cual.figura, de).lejos(5).sinFarola() : null;
		this.cabeza = cual == Especie.JABALI ? new Cabeza(nivel, de) : null;
		if (this.cabeza != null) {
			Vida.pasajera(nivel, this.cabeza);
		}
		if (this.criatura != null) {
			this.deBedrock = null;
			return;
		}
		for (Trozo p : this.traza.piezas) {
			Adorno.Figura f = new Adorno.Figura(nivel, p.modelo, JAVA);
			f.setPosRotInterpolationDuration(SUAVE);
			f.setViewRange(5);
			f.setBrightnessOverride(null);
			this.piezas.add(f);
		}
		this.deBedrock = new FigurasBedrock.Doble(nivel, cual.tipo(), de);
		this.deBedrock.con("gesto", 0);
		this.colocar(de);
		this.posar(0);
		this.todas().forEach(e -> Vida.pasajera(nivel, e));
	}

	private List<Entity> todas() {
		List<Entity> l = new ArrayList<>(this.piezas);
		l.add(this.deBedrock);
		return l;
	}

	public boolean es(Entity e) {
		return this.criatura == null ? e == this.deBedrock : this.criatura.es(e);
	}

	public void gesto(Gesto g) {
		if (g == this.gesto) {
			return;
		}
		this.gesto = g;
		if (this.criatura == null) {
			this.deBedrock.con("gesto", g.postura);
		} else {
			this.criatura.gesto(g.nombre, 1);
		}
	}

	/** Le han dado. Las de generar_fieras.py no tienen cómo notarlo. */
	public void encajar() {
		if (this.criatura != null) {
			this.criatura.encajar();
		}
	}

	/** Lo sigue con la cabeza, si es de las que pueden. @param a o nulo, a nadie */
	public void mirar(Entity a) {
		if (this.criatura != null) {
			this.criatura.mirar(a);
		}
	}

	public Gesto gesto() {
		return this.gesto;
	}

	private void colocar(LivingEntity de) {
		float giro = de.yBodyRot;
		for (Entity e : this.piezas) {
			e.setPos(de.getX(), de.getY(), de.getZ());
			e.setYRot(giro);
		}
		this.deBedrock.setPos(de.getX(), de.getY(), de.getZ());
		this.deBedrock.mirar(giro, giro, 0);
	}

	/** Una vez por tic. @param deprisa bloques por tic que avanza */
	public void tick(LivingEntity de, double deprisa) {
		if (this.criatura != null) {
			this.criatura.llevar(de.getX(), de.getY(), de.getZ(), de.yBodyRot);
			this.criatura.tick();
			if (this.cabeza != null) {
				this.cabeza.seguir();
			}
			return;
		}
		this.t++;
		this.colocar(de);
		this.anda += (Mth.clamp((float) deprisa * 9, 0, 1) - this.anda) * 0.25F;
		this.fase += (this.gesto == Gesto.ATACA ? 0.85F : 0.45F) * (0.5F + 0.5F * this.anda);
		float[] va = this.traza.posturas[this.gesto.postura];
		for (int i = 0; i < va.length; i++) {
			this.postura[i] += (va[i] - this.postura[i]) * 0.36F;
		}
		if (this.t % CADA == 0) {
			this.posar(SUAVE);
		}
	}

	private static float rad(float grados) {
		return grados * Mth.DEG_TO_RAD;
	}

	/** Aquí la cara está en z positiva: el juego da media vuelta a los modelos flotantes. Por eso la x, la z y los giros sobre ellas van al revés que en el generador. */
	private void posar(int tics) {
		float s = this.traza.escala, d = s / 16;
		float[] p = this.postura;
		float lento = Mth.sin(this.t * 0.1F), onda = Mth.sin(this.t * 0.3F);
		Matrix4f todo = new Matrix4f().translate(0, p[SUBE] * d, 0).rotateZ(-rad(p[VUELCA] + p[TIEMBLA] * 7 * onda)).rotateX(-rad(p[ALZA]));
		Matrix4f tronco = new Matrix4f(todo).translate(0, (-p[HUNDE] + 0.6F * lento + this.anda * 1.2F * Math.abs(Mth.sin(this.fase))) * d, 0);
		for (int i = 0; i < this.piezas.size(); i++) {
			Trozo q = this.traza.piezas.get(i);
			boolean pata = q.papel.startsWith("pata");
			Matrix4f m = new Matrix4f(pata ? todo : tronco).translate(-q.eje[0] * d, q.eje[1] * d, -q.eje[2] * d);
			float levanta = 0, mengua = 1;
			if (pata) {
				int k = q.papel.charAt(4) - '0';
				float brazos = k < 2 ? p[BRAZOS] : 0;
				if (this.arana) {
					float f = this.fase + ((k / 2 + k) % 2 == 0 ? 0 : Mth.PI);
					m.rotateY(rad(15 * this.anda * Mth.sin(f)));
					levanta = brazos + p[PLIEGA] + this.anda * 13 * Math.max(0, Mth.cos(f));
				} else {
					m.rotateX(-rad(28 * this.anda * Mth.sin(this.fase + (k == 1 || k == 2 ? Mth.PI : 0)) + brazos));
					mengua = 1 - p[ENCOGE] * (1 - MENGUA);
				}
			} else if (q.papel.equals("cabeza")) {
				m.translate(0, p[ENCOGE] * ADENTRO_Y * d, -p[ENCOGE] * ADENTRO_Z * d);
				m.rotateY(rad((1 - p[ENCOGE]) * 5 * Mth.sin(this.t * 0.06F) + p[TIEMBLA] * 22 * onda)).rotateX(-rad(3 * lento + p[TIEMBLA] * 14 * Mth.cos(this.t * 0.3F)));
				mengua = 1 - p[ENCOGE] * (1 - MENGUA);
			} else if (q.papel.equals("abdomen")) {
				m.rotateY(rad(3 * this.anda * Mth.sin(this.fase))).rotateX(rad(2.5F * lento));
			}
			m.rotateY(rad(q.giro)).rotateZ(-rad(levanta)).scale(mengua).translate(-q.centro[0] * d, q.centro[1] * d, -q.centro[2] * d).scale(s);
			this.piezas.get(i).mover(new Transformation(m), tics);
		}
	}

	public void quitar() {
		if (this.criatura == null) {
			this.todas().forEach(Entity::discard);
		} else {
			this.criatura.quitar();
		}
		if (this.cabeza != null) {
			this.cabeza.discard();
		}
	}
}
