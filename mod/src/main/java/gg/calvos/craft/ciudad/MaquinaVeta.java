package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que se ve de La Veta (herramientas/esculpir_maquinas.py): una pared de cinco por cinco bloques. Los que se rompen dejan sitio y los de encima caen.
 * Las reglas y los premios están en {@link gg.calvos.craft.juego.Veta}. En Bedrock la caída la hace el propio juego, con estas mismas cuentas: ver «veta» en herramientas/generar_bedrock.py.
 */
public final class MaquinaVeta {
	static final float TALLA = 1.3F, CABE = 0.78F;
	/** Lo que ocupa, en bloques. El mueble tiene menos fondo que su hueco: va tan atrás del centro como {@link #ATRAS}, apoyado en la pared. */
	private static final double ANCHO = 4, FONDO = 2, ALTO = 4, ATRAS = 0.9;
	public static final int LADO_BLOQUES = 5, BLOQUES = LADO_BLOQUES * LADO_BLOQUES;
	/** El hueco de los bloques, en puntos: dónde empieza por la izquierda y por abajo, lo que mide cada uno y dónde queda su cara. */
	static final float IZQUIERDA = -14, ABAJO = 16, LADO = 5.6F, CARA = 11.4F;
	/** La placa con el precio y «Ver los premios»: lados, alturas y lo que sobresale. Enseña los premios entera, para que nadie pague sin querer. */
	private static final float[] PLACA = {-14, 14, 4.4F, 10.6F, 13.6F};

	/** Lo que tarda en vaciarse la pared; lo que brillan los que se van a romper y lo que tardan en romperse. */
	public static final int VACIA = 8, BRILLA = 14, ROMPE = 5;
	/** Cómo caen: lo que se acelera cada tic, en bloques, y lo que espera cada columna y, entre los que entran por arriba, cada uno al de debajo, para que no se pisen. */
	static final float CAE = 0.07F, ESPERA_COLUMNA = 1, ESPERA_NUEVO = 4;
	/** Lo que se queda quieta la pared antes de seguir. */
	private static final int ASIENTA = 4;

	private static final Block[] MENAS = {Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.IRON_ORE, Blocks.GOLD_ORE, Blocks.EMERALD_ORE, Blocks.DIAMOND_ORE};
	private static final Brightness NORMAL = new Brightness(13, 13), ENCENDIDO = new Brightness(15, 15), APAGADO = new Brightness(5, 5);

	private static final List<MaquinaVeta> TODAS = new ArrayList<>();

	private enum Fase {
		QUIETA, VACIA, CAE, ROMPE
	}

	/** El hueco es lo que ocupa y lo que se toca; el sitio, el del mueble. */
	private final Puesto hueco, sitio;
	private final Puesto monedas;
	private final Vida.Pieza[] bloques = new Vida.Pieza[BLOQUES];
	private final Vida.Pieza enBedrock;
	/** Lo que hay en cada casilla, por filas desde abajo; cuántas casillas cae; y las que se rompen. */
	private int[] hay = {0, 2, 1, 0, 3, 1, 0, 0, 2, 1, 4, 1, 2, 0, 0, 0, 3, 1, 2, 5, 2, 0, 1, 0, 1};
	private int[] caen = new int[BLOQUES];
	/** Los que entran por arriba en cada columna. */
	private int[] nuevos = new int[LADO_BLOQUES];
	private boolean[] rompen = new boolean[BLOQUES];
	private Fase fase = Fase.QUIETA;
	private int t;
	private int pasos;

	private MaquinaVeta(ServerLevel nivel, Puesto hueco) {
		Vec3 pared = hueco.en(0, 0, -ATRAS * 16 / TALLA);
		Puesto sitio = new Puesto(pared.x, pared.y, pared.z, hueco.giro(), TALLA, CABE);
		this.hueco = hueco;
		this.sitio = sitio;
		this.monedas = sitio.monedas(6.6);
		sitio.cuerpo(nivel, "casino/veta", 0.6F);
		for (int i = 0; i < BLOQUES; i++) {
			int n = i;
			Vec3 p = this.centro(i);
			this.bloques[i] = Vida.poner(p.x, p.y, p.z, () -> new Bloque(nivel, MENAS[this.hay[n]], this.postura(n, 0, 0, 1)));
		}
		Vec3 p = sitio.en(0, 24, 0);
		this.enBedrock = Vida.poner(p.x, p.y, p.z, () -> this.contar(new FigurasBedrock.Ancla(nivel, "veta").con("giro", sitio.giro()), 0).con("paso", this.pasos));
	}

	static void preparar(ServerLevel nivel) {
		TODAS.clear();
		for (JsonElement e : Boceto.DATOS.getAsJsonObject("casino").getAsJsonArray("veta")) {
			TODAS.add(new MaquinaVeta(nivel, Puesto.de(e.getAsJsonObject(), TALLA, CABE)));
		}
	}

	public static List<MaquinaVeta> todas() {
		return TODAS;
	}

	/** Un bloque de Minecraft en pequeño. Lo ven los de Java, tengan o no los gráficos del servidor. */
	private static final class Bloque extends Display.BlockDisplay {
		private Transformation forma;

		Bloque(ServerLevel nivel, Block que, Transformation forma) {
			super(EntityTypes.BLOCK_DISPLAY, nivel);
			this.setBlockState(que.defaultBlockState());
			this.setBrightnessOverride(NORMAL);
			this.setGlowColorOverride(0xFFCC4D);
			this.setViewRange(0.5F);
			this.setWidth(3);
			this.setHeight(3);
			this.mover(forma, 0);
		}

		void mover(Transformation nueva, int tics) {
			if (!nueva.equals(this.forma)) {
				this.forma = nueva;
				this.setTransformationInterpolationDuration(tics);
				this.setTransformationInterpolationDelay(0);
				this.setTransformation(nueva);
			}
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return !Adorno.esBedrock(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	// --- Las posturas ---------------------------------------------------------------------------------------------

	private Vec3 centro(int i) {
		return this.sitio.en(IZQUIERDA + LADO * (i % LADO_BLOQUES + 0.5), ABAJO + LADO * (i / LADO_BLOQUES + 0.5), CARA - LADO / 2);
	}

	/** @param sube en casillas @param sale lo que se adelanta, en puntos */
	private Transformation postura(int i, double sube, double sale, double escala) {
		Quaternionf giro = this.sitio.frente();
		float lado = (float) Math.max(0.001, LADO * 0.985 * TALLA / 16 * escala);
		Vec3 d = this.sitio.hacia(0, LADO * sube, sale);
		Vector3f esquina = giro.transform(new Vector3f(-lado / 2, -lado / 2, -lado / 2));
		return new Transformation(new Vector3f((float) d.x + esquina.x, (float) d.y + esquina.y, (float) d.z + esquina.z), giro, new Vector3f(lado), null);
	}

	/** Las casillas que le quedan por caer a ese bloque. Los nuevos entran por arriba, detrás del rótulo, y esperan su turno. */
	private double falta(int i, double tic) {
		double s = Math.max(0, tic - this.espera(i));
		return Math.max(0, this.caen[i] - CAE * s * s);
	}

	private double espera(int i) {
		int columna = i % LADO_BLOQUES;
		return columna * ESPERA_COLUMNA + ESPERA_NUEVO * Math.max(0, i / LADO_BLOQUES - LADO_BLOQUES + this.nuevos[columna]);
	}

	private void poner(int i, Transformation forma, int tics) {
		if (this.bloques[i].viva()) {
			((Bloque) this.bloques[i].entidad).mover(forma, tics);
		}
	}

	/** Los que se van a romper llevan además un contorno dorado. */
	private void luz(int i, Brightness luz) {
		if (this.bloques[i].viva()) {
			this.bloques[i].entidad.setGlowingTag(luz == ENCENDIDO);
			((Bloque) this.bloques[i].entidad).setBrightnessOverride(luz);
		}
	}

	// --- Los pasos -----------------------------------------------------------------------------------------------------

	/** Se quita todo lo que hay. */
	public void vaciar() {
		this.empezar(Fase.VACIA);
	}

	/**
	 * @param hay lo que queda en cada casilla, por filas desde abajo
	 * @param caen cuántas casillas cae cada uno: los nuevos, desde la fila de encima del hueco
	 * @return lo que tarda en estar todo en su sitio
	 */
	public int caer(int[] hay, int[] caen) {
		this.hay = hay.clone();
		this.caen = caen.clone();
		this.nuevos = new int[LADO_BLOQUES];
		double tarda = 0;
		for (int i = 0; i < BLOQUES; i++) {
			this.nuevos[i % LADO_BLOQUES] += i / LADO_BLOQUES + caen[i] == LADO_BLOQUES ? 1 : 0;
		}
		for (int i = 0; i < BLOQUES; i++) {
			tarda = Math.max(tarda, caen[i] == 0 ? 0 : this.espera(i) + Math.sqrt(caen[i] / CAE));
		}
		for (int i = 0; i < BLOQUES; i++) {
			if (this.bloques[i].viva()) {
				((Bloque) this.bloques[i].entidad).setBlockState(MENAS[hay[i]].defaultBlockState());
			}
			this.luz(i, NORMAL);
			this.poner(i, this.postura(i, caen[i], 0, 1), 0);
		}
		this.empezar(Fase.CAE);
		return (int) Math.ceil(tarda) + ASIENTA;
	}

	public void romper(boolean[] cuales) {
		this.rompen = cuales.clone();
		for (int i = 0; i < BLOQUES; i++) {
			this.luz(i, cuales[i] ? ENCENDIDO : APAGADO);
		}
		this.empezar(Fase.ROMPE);
	}

	/** Todos con la luz de siempre. */
	public void encender() {
		for (int i = 0; i < BLOQUES; i++) {
			this.luz(i, NORMAL);
		}
	}

	private void empezar(Fase fase) {
		this.fase = fase;
		this.t = 0;
		this.pasos = (this.pasos + 1) % 256;
		if (this.enBedrock.viva()) {
			this.contar((FigurasBedrock.Ancla) this.enBedrock.entidad, fase == Fase.VACIA ? 1 : fase == Fase.ROMPE ? 2 : 0).con("paso", this.pasos);
		}
	}

	/** Cada fila, en un número: así caben en pocas propiedades. */
	private FigurasBedrock.Ancla contar(FigurasBedrock.Ancla a, int fase) {
		for (int f = 0; f < LADO_BLOQUES; f++) {
			int hay = 0, caen = 0, rompen = 0;
			for (int c = LADO_BLOQUES - 1; c >= 0; c--) {
				int i = f * LADO_BLOQUES + c;
				hay = hay * MENAS.length + this.hay[i];
				caen = caen * (LADO_BLOQUES + 1) + this.caen[i];
				rompen = rompen * 2 + (this.rompen[i] ? 1 : 0);
			}
			a.con("hay" + f, hay).con("cae" + f, caen).con("rompe" + f, rompen);
		}
		int nuevos = 0;
		for (int c = LADO_BLOQUES - 1; c >= 0; c--) {
			nuevos = nuevos * (LADO_BLOQUES + 1) + this.nuevos[c];
		}
		return a.con("nuevos", nuevos).con("fase", fase);
	}

	/** Avanza un tic. */
	public void tick() {
		if (this.fase == Fase.QUIETA) {
			return;
		}
		int n = this.t++;
		double s = n + Puesto.LLEGA;
		if (n % Puesto.PASO != 0) {
			return;
		}
		for (int i = 0; i < BLOQUES; i++) {
			switch (this.fase) {
				case VACIA -> this.poner(i, this.postura(i, 0, 0, 1 - Math.clamp((s - i % LADO_BLOQUES) / (VACIA - 4), 0, 1)), Puesto.LLEGA);
				case CAE -> this.poner(i, this.postura(i, this.falta(i, s), 0, 1), Puesto.LLEGA);
				default -> {
					if (this.rompen[i]) {
						double sale = Math.min(1, s / 4), late = 0.06 * Math.sin(n * 0.9), va = Math.clamp((s - BRILLA) / ROMPE, 0, 1);
						this.poner(i, this.postura(i, 0, 1.6 * sale, (1 + 0.1 * sale + late) * (1 - va)), Puesto.LLEGA);
					}
				}
			}
		}
		if (n > 40) {
			this.fase = Fase.QUIETA;
		}
	}

	// --- Lo que salta ------------------------------------------------------------------------------------------------

	public void pagar(ServerLevel nivel, UUID quien, int cuantas) {
		Lluvia.pagar(nivel, this.monedas, quien, cuantas);
	}

	public void soltar(ServerLevel nivel, UUID quien, int cuantas) {
		Lluvia.ganar(nivel, this.monedas, quien, cuantas, null, (int) (ABAJO * TALLA));
	}

	/** Los trozos de los que se rompen. */
	public void trozos(ServerLevel nivel, int[] cuales) {
		Arrays.stream(cuales).forEach(i -> {
			Vec3 p = this.centro(i);
			Vec3 d = this.sitio.hacia(0, 0, LADO / 2 + 1);
			nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, MENAS[this.hay[i]].defaultBlockState()), p.x + d.x, p.y, p.z + d.z, 12, 0.12, 0.12, 0.05, 0.06);
		});
	}

	// --- Dónde está -----------------------------------------------------------------------------------------------------

	/** El centro de esas casillas, un poco por delante. */
	public Vec3 centro(int[] cuales) {
		double lado = Arrays.stream(cuales).mapToDouble(i -> i % LADO_BLOQUES + 0.5).average().orElse(2.5), alto = Arrays.stream(cuales).mapToDouble(i -> i / LADO_BLOQUES + 0.5).average().orElse(2.5);
		return this.sitio.en(IZQUIERDA + LADO * lado, ABAJO + LADO * alto - 2, CARA + 6);
	}

	/** Hacia dónde mira: los carteles que salen delante miran igual. */
	public float rumbo() {
		return this.sitio.giro();
	}

	/** Delante de la pared, para los sonidos y lo que se gana en total. */
	public Vec3 delante() {
		return this.sitio.en(0, ABAJO + LADO * 2.1, CARA + 7);
	}

	/** Por debajo del centro, para la tirada gratis: no tapa lo que se gana y se ve también de cerca. */
	public Vec3 debajo() {
		return this.sitio.en(0, ABAJO + 2, CARA + 9);
	}

	/** En el rótulo, para lo que se multiplica. */
	public Vec3 arriba() {
		return this.sitio.en(0, ABAJO + LADO * LADO_BLOQUES - 8, CARA + 9);
	}

	/** Encima del rótulo, donde se celebran los grandes premios. */
	public Vec3 encima() {
		return this.sitio.en(0, 53.8, 13);
	}

	/** Donde se ve lo que cuesta. */
	public Vec3 junto() {
		return this.sitio.en(11, 15, 18);
	}

	public boolean es(int x, int y, int z) {
		return this.hueco.es(x, y, z, ANCHO, FONDO, ALTO);
	}

	/** @param y la altura del bloque que toca */
	public boolean tabla(ServerPlayer j, int y) {
		return this.sitio.placa(j, y, PLACA);
	}
}
