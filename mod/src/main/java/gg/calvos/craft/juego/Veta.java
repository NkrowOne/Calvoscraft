package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.MaquinaVeta;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * La Veta: una pared de cinco por cinco bloques. Se rompen los grupos de cinco o más iguales unidos, caen los de encima y, si se forma otro grupo, ese paga más. Lo que se ve está en {@link MaquinaVeta}.
 * Todas las caídas se sortean al pagar. Lo que devuelve lo comprueba herramientas/pruebas/casino_maquinas.py, que hace estas mismas cuentas.
 */
public final class Veta {
	static final int PRECIO = 25;
	private static final int LADO = MaquinaVeta.LADO_BLOQUES, BLOQUES = MaquinaVeta.BLOQUES;
	/** Los minerales, de menos a más valioso: cuántas veces sale cada uno, de cada cien, y lo que paga un grupo de cinco. */
	private static final String[] MINERALES = {"Carbón", "Cobre", "Hierro", "Oro", "Esmeralda", "Diamante"};
	private static final String[] MENAS = {"coal", "copper", "iron", "gold", "emerald", "diamond"};
	private static final int[] SALEN = {30, 25, 19, 14, 8, 4};
	private static final int[] PAGAN = {10, 12, 25, 50, 250, 1250};
	/** Desde cuántos bloques se paga y por cuánto se multiplica. */
	private static final int[] DESDE = {5, 7, 9};
	private static final int[] TAMANO = {1, 2, 5};
	/** Por cuánto se multiplica cada caída seguida: de la última en adelante, siempre lo mismo. */
	private static final int[] CAIDAS = {1, 2, 3, 5};
	/** Las notas de cada caída que rompe algo. */
	private static final int[] NOTAS = {0, 2, 4, 7, 9, 12};

	private static final Map<MaquinaVeta, Tirada> TIRADAS = new LinkedHashMap<>();

	/** @param casillas por filas desde abajo */
	record Grupo(int mineral, int[] casillas, int gana) {
	}

	/** Lo que hay después de una caída. @param caen cuántas casillas ha bajado cada bloque @param grupos los que se rompen; en el último, ninguno */
	record Paso(int[] hay, int[] caen, List<Grupo> grupos) {
	}

	private static final class Tirada {
		final UUID quien;
		final List<Paso> pasos;
		final int gana;
		final Caja.Jugada caja;
		/** Lo que toca hacer, por orden: cuánto espera antes. */
		final Deque<IntSupplier> sigue = new ArrayDeque<>();
		int espera;

		Tirada(UUID quien, List<Paso> pasos, Caja.Jugada caja) {
			this.quien = quien;
			this.pasos = pasos;
			this.gana = suma(pasos);
			this.caja = caja;
		}
	}

	private Veta() {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (MaquinaVeta m : MaquinaVeta.todas()) {
			if (m.es(p.getX(), p.getY(), p.getZ())) {
				return j -> Maquinas.tocar(j, "veta", m.tabla(j, p.getY()), () -> tirar(j, m), Veta::ventana);
			}
		}
		return null;
	}

	/** Desde el botón de la ventana: en la que tenga delante. */
	static void jugar(ServerPlayer j) {
		MaquinaVeta m = Maquinas.masCerca(j, MaquinaVeta.todas(), MaquinaVeta::delante);
		if (Maquinas.cerca(j, m == null ? null : m.delante(), "La Veta")) {
			tirar(j, m);
		}
	}

	// --- Las cuentas -----------------------------------------------------------------------------------------------------

	private static int mineral() {
		int n = Azar.SORTEO.nextInt(100), m = 0;
		while (n >= SALEN[m]) {
			n -= SALEN[m++];
		}
		return m;
	}

	static int paga(int mineral, int bloques, int caida) {
		int t = DESDE.length - 1;
		while (bloques < DESDE[t]) {
			t--;
		}
		return PAGAN[mineral] * TAMANO[t] * CAIDAS[Math.min(caida, CAIDAS.length - 1)];
	}

	/** Lo que da el mejor grupo, sin contar que vaya detrás de otros. */
	static int mayor() {
		return paga(MINERALES.length - 1, DESDE[DESDE.length - 1], 0);
	}

	private static int suma(List<Paso> pasos) {
		return pasos.stream().flatMap(p -> p.grupos.stream()).mapToInt(Grupo::gana).sum();
	}

	/** Los grupos de iguales que se tocan por un lado. @param caida las que ya han roto algo antes */
	private static List<Grupo> grupos(int[] hay, int caida) {
		List<Grupo> l = new ArrayList<>();
		boolean[] visto = new boolean[BLOQUES];
		for (int i = 0; i < BLOQUES; i++) {
			if (visto[i]) {
				continue;
			}
			List<Integer> suyas = new ArrayList<>(List.of(i));
			visto[i] = true;
			for (int k = 0; k < suyas.size(); k++) {
				int q = suyas.get(k), c = q % LADO;
				for (int v : new int[] {c > 0 ? q - 1 : -1, c < LADO - 1 ? q + 1 : -1, q - LADO, q + LADO}) {
					if (v >= 0 && v < BLOQUES && !visto[v] && hay[v] == hay[i]) {
						visto[v] = true;
						suyas.add(v);
					}
				}
			}
			if (suyas.size() >= DESDE[0]) {
				l.add(new Grupo(hay[i], suyas.stream().mapToInt(q -> q).toArray(), paga(hay[i], suyas.size(), caida)));
			}
		}
		return l;
	}

	private static List<Paso> sortear() {
		List<Paso> pasos = new ArrayList<>();
		int[] hay = IntStream.range(0, BLOQUES).map(i -> mineral()).toArray(), caen = IntStream.range(0, BLOQUES).map(i -> LADO - i / LADO).toArray();
		while (true) {
			List<Grupo> grupos = grupos(hay, pasos.size());
			pasos.add(new Paso(hay, caen, grupos));
			if (grupos.isEmpty()) {
				return pasos;
			}
			boolean[] rotos = rotos(grupos);
			int[] antes = hay;
			hay = new int[BLOQUES];
			caen = new int[BLOQUES];
			for (int c = 0; c < LADO; c++) {
				int f = 0;
				for (int de = 0; de < LADO; de++) {
					if (!rotos[de * LADO + c]) {
						hay[f * LADO + c] = antes[de * LADO + c];
						caen[f * LADO + c] = de - f++;
					}
				}
				for (; f < LADO; f++) {
					hay[f * LADO + c] = mineral();
					caen[f * LADO + c] = LADO - f;
				}
			}
		}
	}

	private static boolean[] rotos(List<Grupo> grupos) {
		boolean[] rotos = new boolean[BLOQUES];
		grupos.forEach(g -> {
			for (int i : g.casillas) {
				rotos[i] = true;
			}
		});
		return rotos;
	}

	// --- La tirada ---------------------------------------------------------------------------------------------------------

	private static void tirar(ServerPlayer j, MaquinaVeta m) {
		Tirada otra = TIRADAS.get(m);
		if (otra != null) {
			Maquinas.ensenar(j, otra.quien.equals(j.getUUID()) ? "&eEspera a que termine tu tirada" : "&eEsta máquina está en uso. Prueba en otra");
			return;
		}
		List<Paso> pasos = sortear();
		Caja.Jugada caja = Caja.abrir(j, "La Veta", PRECIO, suma(pasos));
		if (caja == null) {
			return;
		}
		Tirada t = new Tirada(j.getUUID(), pasos, caja.sorpresa());
		TIRADAS.put(m, t);
		t.sigue.add(() -> {
			m.vaciar();
			return MaquinaVeta.VACIA;
		});
		for (int i = 0; i < pasos.size(); i++) {
			int caida = i;
			Paso p = pasos.get(i);
			t.sigue.add(() -> {
				sonar(m, t, caida == 0 ? "veta_cae" : "veta_sigue", 0.7F, 1, SoundEvents.STONE_PLACE);
				return m.caer(p.hay, p.caen);
			});
			if (!p.grupos.isEmpty()) {
				t.sigue.add(() -> {
					m.romper(rotos(p.grupos));
					sonar(m, t, "veta_brilla", 0.8F, Maquinas.nota(NOTAS[Math.min(caida, NOTAS.length - 1)]), SoundEvents.NOTE_BLOCK_BELL.value());
					return MaquinaVeta.BRILLA;
				});
				t.sigue.add(() -> {
					romper(m, t, p, caida);
					return MaquinaVeta.ROMPE;
				});
			}
		}
		t.sigue.add(() -> {
			terminar(m, t);
			return 4;
		});
		m.pagar(Maquinas.nivel(), t.quien, Maquinas.entran(PRECIO));
		Maquinas.cifras(-PRECIO, 0.8F, m.junto(), m.rumbo(), 30);
		SonidoSuerte.callar(j, "veta_gana", "veta_grande", "nada");
		sonar(m, t, "veta_boton", 0.9F, 1, SoundEvents.STONE_BUTTON_CLICK_ON);
	}

	private static void sonar(MaquinaVeta m, Tirada t, String cual, float volumen, float tono, SoundEvent siNo) {
		SonidoSuerte.sonar(m.delante(), t.quien, cual, volumen, tono, siNo);
	}

	static void tick() {
		MaquinaVeta.todas().forEach(MaquinaVeta::tick);
		TIRADAS.values().removeIf(t -> {
			while (t.espera <= 0) {
				IntSupplier que = t.sigue.poll();
				if (que == null) {
					return true;
				}
				t.espera = que.getAsInt();
			}
			t.espera--;
			return false;
		});
	}

	private static void romper(MaquinaVeta m, Tirada t, Paso p, int caida) {
		int veces = CAIDAS[Math.min(caida, CAIDAS.length - 1)];
		sonar(m, t, "veta_rompe", 0.9F, 1, SoundEvents.STONE_BREAK);
		for (Grupo g : p.grupos) {
			m.trozos(Maquinas.nivel(), g.casillas);
			Maquinas.cifras(g.gana, 0.8F, m.centro(g.casillas), m.rumbo(), 26);
		}
		if (veces > 1) {
			Maquinas.cartel("&6&lx" + veces, 1.1F, m.arriba(), m.rumbo(), 28);
		}
	}

	private static void terminar(MaquinaVeta m, Tirada t) {
		m.encender();
		t.caja.pagar();
		ServerPlayer j = Maquinas.jugador(t.quien);
		if (t.gana == 0) {
			SonidoSuerte.sonar(m.delante(), t.quien, "nada", 0.6F, 1, SoundEvents.NOTE_BLOCK_BASS.value());
		} else {
			boolean grande = t.gana >= PRECIO * 8;
			sonar(m, t, t.gana <= PRECIO ? "recupera" : grande ? "veta_grande" : "veta_gana", grande ? 1 : 0.85F, 1, grande ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP);
			m.soltar(Maquinas.nivel(), t.quien, Maquinas.caen(t.gana, PRECIO));
			// Con un solo grupo, lo que se gana ya se ha visto al romperse.
			if (t.pasos.stream().mapToInt(p -> p.grupos.size()).sum() > 1) {
				Maquinas.cifras(t.gana, grande ? 1.5F : 1.2F, m.delante(), m.rumbo(), 44);
			}
			Casino.premio(t.quien, "La Veta", PRECIO, t.gana, m.encima(), m.rumbo());
		}
		if (j != null) {
			Maquinas.ensenar(j, t.gana == 0 ? "&7Sin premio" : t.gana == PRECIO ? "&fRecuperas tus &e¤" + PRECIO : t.gana < PRECIO ? "&fRecuperas &e¤" + t.gana : "&aHas ganado &e¤" + Texto.numero(t.gana));
		}
		if (t.caja.conSorpresa()) {
			Suerte.ensenarSorpresa(t.quien, m.debajo(), m.rumbo());
		}
	}

	// --- La ventana ------------------------------------------------------------------------------------------------------

	static void ventana(ServerPlayer j) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (int i = MINERALES.length - 1; i >= 0; i--) {
			List<MutableComponent> fila = new ArrayList<>(List.of(Marca.poner(Texto.de("&f" + MINERALES[i]), "celda;dibujo=block/" + MENAS[i] + "_ore")));
			for (int desde : DESDE) {
				fila.add(Texto.de("&e¤" + Texto.numero(paga(i, desde, 0))));
			}
			filas.add(fila);
		}
		List<DialogBody> cuerpo = List.of(
			texto("&fSe rompen los grupos de &e" + DESDE[0] + " &fo más bloques iguales que se tocan por un lado. Los de encima caen y, si forman otro grupo, su premio vale el doble; el tercero, el triple, y a partir del cuarto, cinco veces más.", "Ganas si se juntan " + DESDE[0] + " o más bloques iguales. Los de encima caen y, si forman otro grupo, vale más."),
			Ventanas.vista("veta", "veces=" + Arrays.stream(CAIDAS).mapToObj(String::valueOf).collect(Collectors.joining("/")), Ventanas.tabla("Mineral:210,5 o 6 bloques:160,7 u 8 bloques:160,9 o más", filas)),
			Ventanas.cartel("materiales", "materiales_1_3d", DESDE[DESDE.length - 1] + " diamantes o más", mayor(), Maquinas.monedas(j),
				new Ventanas.Cifra("Grupos seguidos", Arrays.stream(CAIDAS).mapToObj(c -> "x" + c).collect(Collectors.joining(", "))).marca("grupos").nota("Cada grupo multiplica su premio"))
		);
		Maquinas.ventana(j, "La Veta", "veta", cuerpo, PRECIO, "/casino veta");
	}
}
