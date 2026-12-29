package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.NativeImage;
import gg.calvos.craft.CalvosCraft;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * La pantalla de carga del juego: el logotipo sobre la ciudad, de día o de noche según la hora del ordenador. Continúa la
 * apertura de CalvosCraft Launcher, que termina con esta misma imagen, así que se ve entera desde el principio. De noche,
 * las ventanas se encienden según avanza la carga. Los dibujos salen de herramientas/generar_carga.py.
 */
public final class PantallaCarga {
	private static final Identifier LOGO = Identifier.fromNamespaceAndPath("calvoscraft", "carga/logo");
	private static final Identifier GLOBO = Identifier.fromNamespaceAndPath("calvoscraft", "carga/globo");
	private static final Identifier[] CIUDAD = {Identifier.fromNamespaceAndPath("calvoscraft", "carga/noche"), Identifier.fromNamespaceAndPath("calvoscraft", "carga/dia")};
	private static final Identifier[] NORIA = {Identifier.fromNamespaceAndPath("calvoscraft", "carga/noria_noche"), Identifier.fromNamespaceAndPath("calvoscraft", "carga/noria_dia")};

	/** Medidas de los dibujos, en sus propios píxeles. */
	private static final int ANCHO = 640, ALTO = 112, GRUPOS = 8, RUEDA = 72, GIROS = 16, CABINAS = 12, EJE_Y = 50;
	/** Dónde está el logotipo dentro de la imagen del menú principal. */
	private static final int LOGO_X = 112, LOGO_ANCHO = 800, LOGO_ALTO = 174;
	private static final int ORO = 0xFFC933;
	private static final int[] COLORES = {0xFFC933, 0x7FE3FF, 0xF3A9CB, 0xF1F5FD};
	/** Los mismos cielos que el final de la apertura del launcher (src/index.css): arriba y en el horizonte, de noche y de día. */
	private static final int[][] CIELO = {{0x060D1F, 0x1A3A78}, {0x3C93E0, 0xCFEAFF}};
	private static final int NUBES = 5, ESTRELLAS = 60;

	private static boolean preparada;

	private final int momento = esDeDia(ZonedDateTime.now()) ? 1 : 0;
	private final long inicio = Util.getMillis();
	private long antes = inicio;
	private float avance;

	/** De 7:00 a 19:30 en horario de invierno y de 7:00 a 21:00 en el de verano. Donde no se cambia la hora, vale el de invierno. */
	static boolean esDeDia(ZonedDateTime ahora) {
		boolean verano = ahora.getZone().getRules().isDaylightSavings(ahora.toInstant());
		LocalTime hora = ahora.toLocalTime();
		return !hora.isBefore(LocalTime.of(7, 0)) && hora.isBefore(verano ? LocalTime.of(21, 0) : LocalTime.of(19, 30));
	}

	/** Antes de que carguen los recursos del juego, así que las imágenes se leen directamente del mod. */
	public static void registrar(TextureManager texturas) {
		try {
			texturas.registerAndLoad(LOGO, new Imagen(LOGO, "minecraft/textures/gui/title/minecraft", true));
			texturas.registerAndLoad(GLOBO, new Imagen(GLOBO, "calvoscraft/textures/gui/carga/globo", false));
			for (Identifier[] pareja : new Identifier[][] {CIUDAD, NORIA}) {
				for (Identifier id : pareja) {
					texturas.registerAndLoad(id, new Imagen(id, "calvoscraft/textures/gui/" + id.getPath(), false));
				}
			}
			preparada = true;
		} catch (RuntimeException e) {
			CalvosCraft.LOG.warn("No se ha podido preparar la pantalla de carga: se usa la de Minecraft", e);
		}
	}

	/** Si falta alguna imagen, se ve la pantalla de Minecraft. */
	public static boolean preparada() {
		return preparada;
	}

	public int fondo() {
		return ARGB.opaque(CIELO[momento][0]);
	}

	public void dibujar(GuiGraphicsExtractor g, float carga, float alfa) {
		long ahora = Util.getMillis();
		float dt = Math.min(0.1F, (ahora - antes) / 1000F);
		antes = ahora;
		avance += (carga - avance) * (1 - (float) Math.exp(-3.5F * dt));
		float t = (ahora - inicio) / 1000F;
		Medidas m = Medidas.de(g);

		g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), color(CIELO[momento][0], alfa), color(CIELO[momento][1], alfa));
		g.pose().pushMatrix();
		g.pose().scale(m.unidad / (float) m.escala); // A partir de aquí, una unidad es un píxel del dibujo
		cielo(g, m, t, alfa);
		ciudad(g, m, t, alfa);
		g.pose().popMatrix();
		logotipo(g, m, t, alfa);
	}

	/** El sol o la luna suben con la carga. */
	private void cielo(GuiGraphicsExtractor g, Medidas m, float t, float alfa) {
		boolean dia = momento == 1;
		if (!dia) {
			for (int i = 0; i < ESTRELLAS; i++) {
				float brillo = 0.35F + 0.65F * Mth.square(Mth.sin(t * (0.4F + azar(i, 3) * 0.9F) + i));
				int x = (int) (azar(i, 1) * m.ancho), y = (int) (azar(i, 2) * m.alto * 0.62F);
				g.fill(x, y, x + 1, y + 1, color(i % 5 == 0 ? 0xFFE9A8 : 0xDFE8F8, alfa * brillo * 0.8F));
			}
		}
		int astro = dia ? 0xFFF3C4 : 0xE8EEFA;
		g.pose().pushMatrix();
		g.pose().translate(m.ancho * 0.86F, m.alto * (0.62F - 0.44F * suave(avance)));
		for (int i = 0; i < 4; i++) {
			int r = 9 + (3 - i) * 5;
			g.fill(-r, -r, r, r, color(dia ? 0xFFE27A : 0x9DB9EE, alfa * (i == 3 ? 0 : 0.05F + 0.03F * i)));
		}
		g.fill(-9, -9, 9, 9, color(dia ? 0xFFD95E : 0xB9C8E6, alfa));
		g.fill(-7, -7, 7, 7, color(astro, alfa));
		if (!dia) {
			g.fill(-5, -3, -2, 0, color(0xC3D0EA, alfa));
			g.fill(1, 2, 5, 5, color(0xC3D0EA, alfa));
			g.fill(2, -5, 4, -3, color(0xC3D0EA, alfa));
		}
		g.pose().popMatrix();

		for (int i = 0; i < NUBES; i++) {
			int largo = 34 + (int) (azar(i, 5) * 30);
			float recorrido = m.ancho + 2 * largo;
			float x = (azar(i, 6) * recorrido + t * (2.2F + azar(i, 7) * 2.6F)) % recorrido - largo;
			g.pose().pushMatrix();
			g.pose().translate(x, m.alto * (0.06F + 0.42F * ((i * 0.37F) % 1)));
			int tono = color(dia ? 0xFFFFFF : 0x27477F, alfa * (dia ? 0.8F : 0.4F));
			g.fill(0, 5, largo, 10, tono);
			g.fill(largo / 6, 2, largo * 2 / 3, 5, tono);
			g.fill(largo / 3, 0, largo / 2, 2, tono);
			g.fill(largo / 5, 10, largo * 4 / 5, 12, tono);
			g.pose().popMatrix();
		}
		if (dia) {
			g.pose().pushMatrix();
			g.pose().translate(m.ancho * (0.06F + 0.1F * avance) + t * 0.5F, m.alto * (0.3F - 0.1F * avance) + 2.5F * Mth.sin(t * 0.8F));
			g.blit(RenderPipelines.GUI_TEXTURED, GLOBO, 0, 0, 0, 0, 17, 26, 17, 26, ARGB.white(alfa));
			g.pose().popMatrix();
		}
	}

	private void ciudad(GuiGraphicsExtractor g, Medidas m, float t, float alfa) {
		capa(g, m, 0, alfa);
		noria(g, m.centro(), m.suelo() - EJE_Y, t, alfa);
		capa(g, m, 1, alfa);
		if (momento == 1) {
			return;
		}
		// El último grupo se enciende antes del final, para que se llegue a ver
		for (int i = 0; i < GRUPOS; i++) {
			float luz = Mth.clamp(avance * (GRUPOS + 1.5F) - i, 0, 1);
			if (luz > 0) {
				float vive = 0.88F + 0.12F * Mth.sin(t * (0.7F + i * 0.13F) + i * 2);
				capa(g, m, 2 + i, alfa * luz * vive);
			}
		}
	}

	/** Una fila de la imagen de la ciudad, centrada y repetida si la pantalla es más ancha. */
	private void capa(GuiGraphicsExtractor g, Medidas m, int fila, float alfa) {
		int filas = momento == 1 ? 2 : 2 + GRUPOS;
		g.pose().pushMatrix();
		g.pose().translate(m.centro() - ANCHO / 2F, m.suelo() - ALTO);
		int lados = Math.max(0, Mth.ceil((m.ancho / 2F - ANCHO / 2F) / ANCHO));
		for (int i = -lados; i <= lados; i++) {
			g.blit(RenderPipelines.GUI_TEXTURED, CIUDAD[momento], i * ANCHO, 0, 0, fila * ALTO, ANCHO, ALTO, ANCHO, filas * ALTO, ARGB.white(alfa));
		}
		g.pose().popMatrix();
	}

	private void noria(GuiGraphicsExtractor g, float x, float y, float t, float alfa) {
		int paso = (int) (t * 7); // Cada postura gira un poco más, hasta que un radio ocupa el sitio del siguiente
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.blit(RenderPipelines.GUI_TEXTURED, NORIA[momento], -RUEDA / 2, -RUEDA / 2, paso % GIROS * RUEDA, 0, RUEDA, RUEDA, GIROS * RUEDA, RUEDA, ARGB.white(alfa));
		for (int i = 0; i < CABINAS; i++) {
			float a = (i + paso / (float) GIROS) * Mth.TWO_PI / CABINAS;
			int cx = Math.round(32 * Mth.cos(a)), cy = Math.round(32 * Mth.sin(a));
			int tono = COLORES[i % COLORES.length];
			g.fill(cx - 2, cy, cx + 2, cy + 4, color(momento == 1 ? tono : ARGB.scaleRGB(tono, 0.75F), alfa));
			g.fill(cx - 1, cy + 1, cx + 1, cy + 3, color(momento == 1 ? 0x4C7FA8 : 0xFFE9A8, alfa));
		}
		g.pose().popMatrix();
	}

	private void logotipo(GuiGraphicsExtractor g, Medidas m, float t, float alfa) {
		int ancho = m.logoAncho(), alto = ancho * LOGO_ALTO / LOGO_ANCHO;
		g.pose().pushMatrix();
		g.pose().scale(1F / m.escala); // En píxeles de la pantalla
		g.pose().translate((m.pantallaAncho - ancho) / 2, m.pantallaAlto * 0.4F - alto / 2F);
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, 0, 0, LOGO_X, 0, ancho, alto, LOGO_ANCHO, LOGO_ALTO, 1024, 256, ARGB.white(alfa));
		// Un destello inclinado recorre las letras: la propia imagen, sumada a sí misma en una franja estrecha
		float paso = (t % 3.8F - 0.5F) / 1.1F;
		if (paso > 0 && paso < 1) {
			int franjas = 12, bandas = 8, fino = LOGO_ANCHO / 80;
			for (int b = 0; b < bandas; b++) {
				int v0 = LOGO_ALTO * b / bandas, v1 = LOGO_ALTO * (b + 1) / bandas;
				float centro = paso * (LOGO_ANCHO + 260) - 100 - v0 * 0.35F;
				for (int f = 0; f < franjas; f++) {
					int u = Math.round(centro / fino) * fino + (f - franjas / 2) * fino;
					if (u < 0 || u + fino > LOGO_ANCHO) {
						continue;
					}
					float fuerza = Mth.square(Math.max(0, 1 - Math.abs(u + fino / 2F - centro) / (franjas * fino / 2F)));
					int x0 = u * ancho / LOGO_ANCHO, x1 = (u + fino) * ancho / LOGO_ANCHO;
					int y0 = v0 * alto / LOGO_ALTO, y1 = v1 * alto / LOGO_ALTO;
					g.blit(RenderPipelines.MOJANG_LOGO, LOGO, x0, y0, LOGO_X + u, v0, x1 - x0, y1 - y0, fino, v1 - v0, 1024, 256, ARGB.white(alfa * fuerza * 0.8F));
				}
			}
		}
		g.pose().popMatrix();
	}

	/** La línea dorada de la apertura del launcher. */
	public void linea(GuiGraphicsExtractor g, float alfa) {
		Medidas m = Medidas.de(g);
		int ancho = m.logoAncho() * 3 / 5, alto = Math.max(3, m.pantallaAlto / 200), hecho = Math.round(ancho * avance);
		g.pose().pushMatrix();
		g.pose().scale(1F / m.escala);
		g.pose().translate((m.pantallaAncho - ancho) / 2, m.pantallaAlto * 0.6F);
		g.fill(0, 0, ancho, alto, color(momento == 1 ? 0x0F2F66 : 0xB7C6E2, alfa * (momento == 1 ? 0.4F : 0.28F)));
		g.fill(0, 0, hecho, alto, color(ORO, alfa));
		g.pose().popMatrix();
	}

	private static float suave(float x) {
		float y = 1 - Mth.clamp(x, 0, 1);
		return 1 - y * y * y;
	}

	/** Siempre el mismo valor entre 0 y 1 para cada estrella o nube. */
	private static float azar(int i, int dato) {
		return Mth.frac(Mth.sin(i * 12.9898F + dato * 78.233F) * 43.7585F + i * 0.6180339F * dato);
	}

	private static int color(int rgb, float alfa) {
		return ARGB.color(Mth.clamp(alfa, 0, 1), rgb);
	}

	/** Cada píxel del dibujo ocupa un número entero de píxeles de la pantalla, para que se vea nítido. */
	private record Medidas(int escala, int pantallaAncho, int pantallaAlto, int unidad, int ancho, int alto) {
		static Medidas de(GuiGraphicsExtractor g) {
			var ventana = Minecraft.getInstance().getWindow();
			int escala = Math.max(1, ventana.getGuiScale());
			int w = g.guiWidth() * escala, h = g.guiHeight() * escala;
			int unidad = Math.max(1, Math.round(h / 270F));
			return new Medidas(escala, w, h, unidad, Mth.ceil((float) w / unidad), Mth.ceil((float) h / unidad));
		}

		/** En píxeles del dibujo, pero exactos: la pantalla no siempre mide un número entero de ellos. */
		float centro() {
			return pantallaAncho / 2F / unidad;
		}

		float suelo() {
			return (float) pantallaAlto / unidad;
		}

		int logoAncho() {
			return (int) Math.min(pantallaAncho * 0.56F, pantallaAlto * 1.1F);
		}
	}

	private static final class Imagen extends ReloadableTexture {
		private final String ruta;
		private final boolean suave;

		Imagen(Identifier id, String ruta, boolean suave) {
			super(id);
			this.ruta = "/assets/" + ruta + ".png";
			this.suave = suave;
		}

		@Override
		public TextureContents loadContents(ResourceManager recursos) throws IOException {
			try (InputStream datos = PantallaCarga.class.getResourceAsStream(ruta)) {
				if (datos == null) {
					throw new FileNotFoundException(ruta);
				}
				return new TextureContents(NativeImage.read(datos), new TextureMetadataSection(suave, true, MipmapStrategy.MEAN, 0));
			}
		}
	}
}
