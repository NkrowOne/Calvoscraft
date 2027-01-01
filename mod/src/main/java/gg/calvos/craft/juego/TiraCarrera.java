package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.CarreraCerdos.Fase;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

/**
 * Lo que ven arriba de la pantalla quienes están en la carrera de cerdos: el puesto y el recorrido de los seis mientras corren y, el resto del tiempo, lo que paga cada uno y lo que falta para la próxima.
 * El dibujo es de herramientas/generar_tira_carrera.py, con estas mismas medidas. Bedrock no puede colocarlo y ve una barra con las caras en orden.
 */
final class TiraCarrera {
	private static final Lamina DIBUJO = new Lamina("tira_carrera.json", "tira");
	private static final int ANCHO = 212, IZQUIERDA = 12, HUECO = 34, CARA = 15, PISTA = 20, LARGO = 184, MARCA = 9, CENTRO = 114;
	private static final int BLANCO = 0xF4F7FF, ORO = 0xFFD65C;
	private static final int CERDOS = CarreraCerdos.CERDOS.size();

	/** Una por cerdo, para quien ha apostado por él, y la última, para quien solo mira. Cada una, con otra vacía detrás: el dibujo ocupa el sitio de dos barras. */
	private static final List<Tira> TIRAS = new ArrayList<>();

	private static final class Tira {
		private final int suyo;
		private final ServerBossEvent barra = nueva(BossEvent.BossBarColor.BLUE), hueco = nueva(BossEvent.BossBarColor.BLUE), sencilla = nueva(BossEvent.BossBarColor.YELLOW);

		private Tira(int suyo) {
			this.suyo = suyo;
			this.hueco.setName(DIBUJO.pieza(Lamina.mover(1)));
		}

		private List<ServerBossEvent> todas() {
			return List.of(this.barra, this.hueco, this.sencilla);
		}
	}

	private TiraCarrera() {
	}

	private static ServerBossEvent nueva(BossEvent.BossBarColor color) {
		return new ServerBossEvent(UUID.randomUUID(), Component.empty(), color, BossEvent.BossBarOverlay.PROGRESS);
	}

	/** Se la enseña a estos jugadores y se la quita a los demás. */
	static void ver(Collection<ServerPlayer> quienes) {
		if (TIRAS.isEmpty()) {
			if (quienes.isEmpty()) {
				return;
			}
			for (int i = 0; i <= CERDOS; i++) {
				TIRAS.add(new Tira(i));
			}
		}
		for (Tira t : TIRAS) {
			for (ServerBossEvent b : t.todas()) {
				List.copyOf(b.getPlayers()).stream().filter(j -> !quienes.contains(j) || cual(j) != t.suyo).forEach(b::removePlayer);
			}
		}
		for (ServerPlayer j : quienes) {
			Tira t = TIRAS.get(cual(j));
			if (PaqueteRecursos.tiene(j) && !Bedrock.es(j)) {
				t.barra.addPlayer(j);
				t.hueco.addPlayer(j);
			} else {
				t.sencilla.addPlayer(j);
			}
		}
	}

	private static int cual(ServerPlayer j) {
		CarreraCerdos.Apuesta a = CarreraCerdos.de(j.getUUID());
		return a == null ? CERDOS : a.cerdo;
	}

	/** @param orden los cerdos, del primero al último @param pagan lo que paga cada cerdo @param van por dónde va cada uno, de 0 a 1 @param faltan los segundos para la próxima */
	static void poner(Fase fase, List<Integer> orden, int[] pagan, double[] van, int faltan) {
		for (Tira t : TIRAS) {
			if (!t.barra.getPlayers().isEmpty()) {
				t.barra.setName(dibujar(t.suyo, fase, orden, pagan, van, faltan));
			}
			if (!t.sencilla.getPlayers().isEmpty()) {
				t.sencilla.setName(escribir(t.suyo, fase, orden, pagan, faltan));
				t.sencilla.setProgress((float) (fase == Fase.CARRERA ? van[orden.getFirst()] : Math.clamp(faltan / 38.0, 0, 1)));
			}
		}
	}

	private static String frase(Fase fase, int faltan) {
		return fase == Fase.SALIDA ? "¡Preparados!" : "Próxima carrera en";
	}

	private static Component dibujar(int suyo, Fase fase, List<Integer> orden, int[] pagan, double[] van, int faltan) {
		boolean puestos = fase == Fase.CARRERA || fase == Fase.RESULTADO;
		MutableComponent t = Component.empty().withStyle(Style::withoutShadow).append(DIBUJO.pieza(DIBUJO.datos.get("panel").getAsString()));
		if (suyo < CERDOS) {
			t.append(en("mio", -1, IZQUIERDA + HUECO * orden.indexOf(suyo), HUECO));
		}
		if (puestos) {
			t.append(DIBUJO.pieza(DIBUJO.datos.get("medallas").getAsString()));
		}
		for (int k = 0; k < CERDOS; k++) {
			int c = orden.get(k), x = IZQUIERDA + HUECO * k;
			t.append(en("cara", c, x + (puestos ? 15 : 2), CARA));
			if (!puestos) {
				t.append(DIBUJO.escribir("tira_paga", 8.2, x + 18, "×" + pagan[c], ORO));
			}
		}
		if (fase == Fase.CARRERA) {
			t.append(DIBUJO.pieza(DIBUJO.datos.get("curso").getAsString()));
			// El primero, encima de los demás, y el suyo, encima de todos.
			for (int k = CERDOS - 1; k >= 0; k--) {
				if (orden.get(k) != suyo) {
					t.append(en("marca", orden.get(k), donde(van[orden.get(k)]), MARCA));
				}
			}
			if (suyo < CERDOS) {
				t.append(en("marca_mia", suyo, donde(van[suyo]), MARCA));
			}
		} else {
			String frase = frase(fase, faltan), cuanto = faltan + " s";
			double ancho = DIBUJO.ancho(frase, 8.6), todo = fase == Fase.SALIDA ? ancho : ancho + 4 + DIBUJO.ancho(cuanto, 8.6);
			t.append(DIBUJO.escribir("tira_texto", 8.6, CENTRO - todo / 2, frase, fase == Fase.SALIDA ? ORO : BLANCO));
			if (fase != Fase.SALIDA) {
				t.append(DIBUJO.escribir("tira_texto", 8.6, CENTRO - todo / 2 + ancho + 4, cuanto, ORO));
			}
		}
		return t.append(DIBUJO.pieza(Lamina.mover(ANCHO)));
	}

	private static int donde(double va) {
		return (int) Math.round(PISTA + LARGO * va - MARCA / 2.0);
	}

	private static MutableComponent en(String cual, int n, int x, int ancho) {
		return DIBUJO.en((n < 0 ? DIBUJO.datos.get(cual) : DIBUJO.datos.getAsJsonArray(cual).get(n)).getAsString(), x, ancho, 0xFFFFFF);
	}

	/** Para quien no ve el dibujo. */
	private static Component escribir(int suyo, Fase fase, List<Integer> orden, int[] pagan, int faltan) {
		if (fase == Fase.SALIDA) {
			return Texto.de("&e" + frase(fase, faltan));
		}
		MutableComponent t = Component.empty();
		if (fase != Fase.CARRERA) {
			t.append(Texto.de("&f" + frase(fase, faltan) + " &e" + faltan + " s"));
			return t;
		}
		for (int k = 0; k < CERDOS; k++) {
			int c = orden.get(k);
			t.append(Texto.de((k == 0 ? "" : " ") + (c == suyo ? "&a&l" : k == 0 ? "&e" : "&f") + (k + 1) + ".º")).append(Component.translatableWithFallback("calvoscraft.cerdo." + (c + 1), " " + CarreraCerdos.CERDOS.get(c)));
		}
		return t;
	}
}
