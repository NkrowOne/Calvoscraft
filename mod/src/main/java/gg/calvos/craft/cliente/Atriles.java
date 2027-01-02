package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Conjunta;
import gg.calvos.craft.juego.Conjunta.Parte;
import gg.calvos.craft.juego.Tema;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Lo que se ve al tocar entre varios ({@link Banda}). Arriba y en el centro, cada cual con su instrumento, su parte y un aro de luz que se llena con lo que acierta. Los une una cuerda,
 * que vibra más cuanto mejor suenan juntos. La parte que no toca nadie la pone la canción y se queda apagada. También, la invitación a unirse a quien ya está tocando cerca.
 */
final class Atriles {
	/** El color de cada parte, de 0 a 1 ({@link Luces#color}). */
	private static final Map<Parte, Integer> COLORES = new EnumMap<>(Map.of(Parte.MELODIA, Luces.color(1), Parte.SEGUNDA, Luces.color(.8F), Parte.ACORDES, Luces.color(.5F), Parte.RITMO, Luces.color(.76F), Parte.BAJO, Luces.color(.05F)));
	private static final int ENTRE = 96, RADIO = 21, VUELTA = 48, ALTO = 62;

	/** Uno de los que se dibujan, o una parte que no lleva nadie. @param nombre null si esa parte está libre; @param lleva el instrumento, sin la carpeta; @param acierta de 0 a 1 */
	record Musico(String nombre, String lleva, Parte parte, float acierta, boolean yo) {
	}

	private static float alfa, conInvita, vale = 1;
	private static long antes;
	private static List<Musico> ultimos = List.of();
	private static Banda.Oferta ultima;

	private Atriles() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "banda"), Atriles::dibujar);
	}

	private static float acerca(float a, float b, float cuanto) {
		return a + (b - a) * Math.min(1, cuanto);
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F);
		antes = ahora;
		Minecraft mc = Minecraft.getInstance();
		List<Banda.Uno> tocan = Banda.musicos();
		Banda.Oferta o = Banda.oferta();
		alfa = acerca(alfa, tocan.isEmpty() ? 0 : 1, dt * (tocan.isEmpty() ? 4 : 6));
		conInvita = acerca(conInvita, o == null ? 0 : 1, dt * (o == null ? 9 : 5));
		if (o != null) {
			ultima = o;
		}
		if (!tocan.isEmpty() && mc.player != null) {
			ultimos = todos(mc, tocan);
			float suman = (float) tocan.stream().mapToInt(u -> u.tanto).average().orElse(100) / 100;
			vale = acerca(vale, suman, dt * 6);
		}
		boolean teclas = TecladoMusical.timbre() != null;
		if (mc.gui.screen() != null && !teclas) {
			return;
		}
		Pintor p = new Pintor(g);
		if (alfa > .02F) {
			p.alfa = alfa;
			musicos(p, p.ancho / 2F, ALTO, ultimos, vale, ahora);
		}
		if (conInvita > .02F && ultima != null && !teclas) {
			// En un piano, unirse es una más de sus opciones.
			p.alfa = conInvita;
			String quien = ultima.quien() + (ultima.otros() == 0 ? "" : " y " + ultima.otros() + " más");
			invita(p, p.ancho / 2F, p.alto - 150, quien + (ultima.otros() == 0 ? " toca «" : " tocan «") + ultima.cual().titulo + "»", ultima.parte());
		}
		p.fin();
	}

	/** Primero, los que tocan, en el orden en que llegaron; después, las partes libres. */
	private static List<Musico> todos(Minecraft mc, List<Banda.Uno> tocan) {
		List<Musico> l = new ArrayList<>();
		for (Banda.Uno u : tocan) {
			boolean yo = u.quien == mc.player.getId();
			l.add(new Musico(yo ? "Tú" : u.nombre, u.instrumento, u.parte, u.tanto / 100F, yo));
		}
		Banda.libres().forEach(x -> l.add(new Musico(null, "", x, 0, false)));
		return l;
	}

	private static ItemStack instrumento(String cual) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "arma/" + cual));
		return i;
	}

	/** @param y el centro de los aros; @param juntos lo que aciertan entre todos, de 0 a 1 */
	private static void musicos(Pintor p, float cx, float y, List<Musico> l, float juntos, long ahora) {
		float ancho = (l.size() - 1) * ENTRE, izq = cx - ancho / 2;
		p.velo(izq - 120, y - 62, ancho + 240, 150, Luces.opaco(Luces.VELO, .5F));
		for (int i = 1; i < l.size(); i++) {
			cuerda(p, izq + (i - 1) * ENTRE + RADIO + 5, izq + i * ENTRE - RADIO - 5, y, l.get(i - 1), l.get(i), juntos, ahora);
		}
		for (int i = 0; i < l.size(); i++) {
			musico(p, izq + i * ENTRE, y, l.get(i), ahora);
		}
		float base = y + RADIO + 52;
		if (Banda.falta() > 0) {
			entrada(p, cx, base, Banda.falta());
			return;
		}
		String cien = Math.round(100 * juntos) + " %";
		float mide = p.mide("gruesa_13", "Juntos") + 7 + p.mide("gruesa_18", cien), x = cx - mide / 2;
		Luces.flota(p, "gruesa_13", "Juntos", x, base - 1, Luces.CLARO, .85F);
		Luces.flota(p, "gruesa_18", cien, x + mide - p.mide("gruesa_18", cien), base, ARGB.srgbLerp(Luces.suave((juntos - .8F) / .15F), Luces.BLANCO, Luces.ORO), .97F);
	}

	/** La cuenta atrás de quien se acaba de unir: en el último compás, pulso a pulso. */
	private static void entrada(Pintor p, float cx, float base, float falta) {
		Conjunta c = Conjunta.de(Banda.mio());
		if (c == null) {
			return;
		}
		float pulso = (float) (c.compas / c.pulsos);
		int quedan = (int) Math.ceil(falta / pulso);
		if (quedan > c.pulsos) {
			String dice = "Entras en";
			String cuanto = Math.round(falta / 1000) + " s";
			float mide = p.mide("gruesa_13", dice) + 7 + p.mide("gruesa_18", cuanto), x = cx - mide / 2;
			Luces.flota(p, "gruesa_13", dice, x, base - 1, Luces.CLARO, .9F);
			Luces.flota(p, "gruesa_18", cuanto, x + mide - p.mide("gruesa_18", cuanto), base, Luces.BLANCO, .97F);
			return;
		}
		// Cada número entra de golpe y se apaga hasta el siguiente.
		float va = 1 - (falta / pulso - (quedan - 1));
		Luces.centrado(p, "gruesa_26", String.valueOf(quedan), cx, base + 6, Luces.ORO, 1 - .55F * va);
	}

	private static void musico(Pintor p, float cx, float y, Musico m, long ahora) {
		boolean libre = m.nombre == null;
		int color = COLORES.get(m.parte);
		float r = m.yo ? RADIO + 2 : RADIO, late = m.yo ? .5F + .5F * (float) Math.sin(ahora / 240.0) : 0;
		if (!libre) {
			int halo = Math.round(2 * r + 34 + 5 * late);
			p.imagenDe("escena/brillo", cx - halo / 2F, y - halo / 2F, halo, Luces.opaco(color, .2F + .28F * m.acierta));
		}
		p.borde(cx - r, y - r, 2 * r, 2 * r, r, 1, Luces.opaco(Luces.CLARO, libre ? .3F : .26F));
		if (libre) {
			Mastil.pinta(p, "corchea_hueco", cx, y, .62F, Luces.opaco(Luces.CLARO, .5F));
		} else {
			aro(p, cx, y, r, m.acierta, color);
			float crece = Luces.suave(p.alfa);
			if (crece > .05F) {
				// Un objeto no se puede hacer transparente: al aparecer o irse, crece o encoge.
				p.girar(p.encajar(cx), p.encajar(y), crece, 0);
				p.objeto(instrumento(m.lleva), 0, 0, 28);
				p.soltar();
			}
		}
		Luces.centrado(p, "gruesa_13", libre ? "Libre" : m.nombre, cx, y + r + 15, Luces.BLANCO, libre ? .5F : .95F);
		Luces.centrado(p, "gruesa_10", m.parte.nombre, cx, y + r + 27, libre ? Luces.CLARO : Luces.claro(color, .35F), libre ? .5F : .92F);
	}

	private static void aro(Pintor p, float cx, float cy, float r, float cuanto, int color) {
		int n = Math.max(2, Math.round(VUELTA * cuanto) + 1);
		float[] x = new float[n], y = new float[n], grosor = new float[n], halo = new float[n];
		int[] tinte = new int[n], luz = new int[n];
		for (int k = 0; k < n; k++) {
			double va = 2 * Math.PI * (cuanto * k / (n - 1) - .25);
			x[k] = cx + r * (float) Math.cos(va);
			y[k] = cy + r * (float) Math.sin(va);
			grosor[k] = 2.6F;
			halo[k] = 9;
			tinte[k] = Luces.opaco(Luces.claro(color, .2F), .97F);
			luz[k] = Luces.opaco(color, .34F);
		}
		p.luz(x, y, halo, luz, n);
		p.cinta(x, y, grosor, tinte, n);
	}

	/** La cuerda que une a dos: vibra con lo que aciertan; si una de las partes está libre, cuelga quieta. */
	private static void cuerda(Pintor p, float de, float a, float cy, Musico uno, Musico otro, float juntos, long ahora) {
		boolean viva = uno.nombre != null && otro.nombre != null;
		int n = 22;
		float[] x = new float[n], y = new float[n], grosor = new float[n], halo = new float[n];
		int[] tinte = new int[n], luz = new int[n];
		for (int k = 0; k < n; k++) {
			float va = k / (n - 1F), panza = (float) Math.sin(Math.PI * va);
			x[k] = de + (a - de) * va;
			y[k] = cy + panza * (viva ? 5 * juntos * (float) Math.sin(ahora / 46.0) * (float) Math.cos(3 * Math.PI * va) : 6);
			int c = ARGB.srgbLerp(va, COLORES.get(uno.parte), COLORES.get(otro.parte));
			grosor[k] = viva ? 1.5F : 1;
			halo[k] = 8;
			tinte[k] = viva ? Luces.opaco(Luces.claro(c, .35F), .9F) : Luces.opaco(Luces.CLARO, .26F);
			luz[k] = Luces.opaco(c, .4F * juntos * juntos);
		}
		if (viva) {
			p.luz(x, y, halo, luz, n);
		}
		p.cinta(x, y, grosor, tinte, n);
	}

	/** Alguien toca cerca una canción en la que cabe lo que se lleva en la mano. @param base la de la tecla */
	private static void invita(Pintor p, float cx, float base, String dice, Parte parte) {
		String suya = "Tu parte: " + parte.suya;
		String tecla = Minecraft.getInstance().options.keySwapOffhand.getTranslatedKeyMessage().getString(), une = "Tocar juntos";
		float ancho = p.mide("gruesa_18", dice);
		p.velo(cx - ancho / 2 - 90, base - 84, ancho + 180, 132, Luces.opaco(Luces.VELO, .62F));
		Luces.centrado(p, "gruesa_18", dice, cx, base - 46, Luces.BLANCO, 1);
		Luces.centrado(p, "fina_14", suya, cx, base - 27, Luces.claro(COLORES.get(parte), .45F), .97F);
		float suyo = p.mide("gruesa_15", une), x = cx - (suyo - 28) / 2;
		Salida.tecla(p, tecla, x - 10, base, 1);
		Luces.flota(p, "gruesa_15", une, x, base, Luces.ORO, 1);
	}

	/** Una frase entera sin que nadie falle: también lo ve quien los mira. */
	static void aUna(Minecraft mc, List<Banda.Uno> tocan) {
		for (Banda.Uno u : tocan) {
			Entity e = mc.level.getEntity(u.quien);
			for (int i = 0; e != null && i < 7; i++) {
				double va = 2 * Math.PI * i / 7;
				mc.level.addParticle(ParticleTypes.NOTE, e.getX() + .7 * Math.cos(va), e.getY() + 2.1, e.getZ() + .7 * Math.sin(va), i / 7.0, 0, 0);
			}
		}
	}

	/** La parte que toca, para decirla debajo del título; null si no toca entre varios. */
	static String parte() {
		Tema t = Banda.mio();
		return t == null || Conjunta.de(t) == null ? null : Conjunta.de(t).parte(t).suya;
	}
}
