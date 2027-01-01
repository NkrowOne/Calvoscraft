package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.ciudad.MusicaFiesta;
import gg.calvos.craft.ciudad.SalaFiestas;
import gg.calvos.craft.ciudad.SalaFiestas.Flecha;
import gg.calvos.craft.ciudad.SalaFiestas.Maquina;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Las dos máquinas de baile del Party Club Sahur. Suben flechas al ritmo de la música y hay que pulsar la tecla de moverse que corresponda cuando llegan arriba.
 * Quien toca la otra máquina mientras corre la cuenta atrás baila lo mismo, y al final se comparan. No da monedas: solo la mejor marca de cada uno.
 * Para que quien juega no se mueva del sitio, su cliente cree que lo rodean barreras. En el mundo no hay ninguna.
 */
final class Baile {
	/** @param tema el archivo de su música, de 36 segundos a 120 pulsaciones (herramientas/preparar_musica_fiesta.py) */
	private enum Nivel {
		FACIL("Fácil", "Para empezar", "baile_0"), NORMAL("Normal", "Una flecha en cada golpe", "baile_1"), DIFICIL("Difícil", "También entre golpes, y a pares", "baile_2");

		private final String nombre, dice, tema;

		Nivel(String nombre, String dice, String tema) {
			this.nombre = nombre;
			this.dice = dice;
			this.tema = tema;
		}
	}

	/** Un golpe de la música, en tics, y el compás que suena antes de la primera flecha. */
	private static final int GOLPE = 10, ENTRADA = 4 * GOLPE, COMPASES = 16;
	/** La cuenta atrás, que es también lo que se espera a que alguien se una. */
	private static final int ESPERA = 100;
	/** A cuántos tics del golpe se acierta. */
	private static final int PERFECTO = 2, BIEN = 4;
	/** Lo que tarda el aviso de una tecla además de la conexión, y lo más que se compensa. */
	private static final int REACCION = 1, TOPE = 10;
	private static final int FIN = 30;

	/** @param cuando en tics desde que empieza la música */
	private record Nota(int cuando, int calle) {
	}

	private static final class Paso {
		private final Nota nota;
		private Flecha flecha;
		private boolean hecho;

		private Paso(Nota nota) {
			this.nota = nota;
		}

		private void terminar() {
			this.hecho = true;
			if (this.flecha != null) {
				this.flecha.quitar();
				this.flecha = null;
			}
		}
	}

	private static final class Bailarin {
		private final ServerPlayer j;
		private final Maquina maquina;
		private final List<Paso> pasos;
		private boolean[] pulsa = new boolean[5];
		private int puntos, perfectas, buenas, falladas, racha, mejorRacha;

		private Bailarin(ServerPlayer j, Maquina maquina, List<Nota> notas) {
			this.j = j;
			this.maquina = maquina;
			this.pasos = notas.stream().map(Paso::new).toList();
		}
	}

	private static final class Partida {
		private final Nivel nivel;
		private final List<Nota> notas;
		private final List<Bailarin> bailan = new ArrayList<>();
		private int t = -ESPERA;

		private Partida(Nivel nivel) {
			this.nivel = nivel;
			this.notas = notas(nivel);
		}
	}

	private static final List<Partida> PARTIDAS = new ArrayList<>();

	private Baile() {
	}

	/** Siempre los mismos en cada nivel: así las marcas se pueden comparar. Nunca tres veces seguidas la misma flecha. */
	private static List<Nota> notas(Nivel nivel) {
		Random r = new Random(1200 + nivel.ordinal());
		List<Nota> l = new ArrayList<>();
		int una = -1, otra = -1;
		for (int c = 0; c < COMPASES; c++) {
			for (int medio = 0; medio < 8; medio++) {
				boolean golpe = medio % 2 == 0, ultimo = c == COMPASES - 1;
				boolean hay = switch (nivel) {
					case FACIL -> medio % 4 == 0 || golpe && c >= COMPASES / 2 && c % 2 == 1;
					case NORMAL -> golpe || c >= 4 && c % 2 == 1 && medio == 5;
					case DIFICIL -> golpe || r.nextInt(100) < (c < 4 ? 25 : 50);
				};
				if (!hay || ultimo && medio > 4) {
					continue;
				}
				int calle = r.nextInt(4);
				while (calle == una && una == otra) {
					calle = r.nextInt(4);
				}
				otra = una;
				una = calle;
				int cuando = ENTRADA + c * 4 * GOLPE + medio * GOLPE / 2;
				l.add(new Nota(cuando, calle));
				if (nivel == Nivel.DIFICIL && medio == 0 && c % 2 == 1) {
					l.add(new Nota(cuando, 3 - calle));
				}
			}
		}
		return l;
	}

	static boolean juega(ServerPlayer j) {
		return PARTIDAS.stream().anyMatch(p -> p.bailan.stream().anyMatch(b -> b.j == j));
	}

	private static boolean ocupada(Maquina m) {
		return PARTIDAS.stream().anyMatch(p -> p.bailan.stream().anyMatch(b -> b.maquina == m));
	}

	// --- Empezar ---------------------------------------------------------------------------------------------------

	static void tocar(ServerPlayer j, int cual) {
		Maquina m = SalaFiestas.maquinas().get(cual);
		if (ocupada(m)) {
			Fiesta.encima(j, "&eEsta máquina está en uso. Prueba en la otra");
			return;
		}
		for (Partida p : PARTIDAS) {
			if (p.t < -20) {
				entrar(j, p, m);
				p.bailan.forEach(b -> Fiesta.encima(b.j, "&e" + j.getGameProfile().name() + " &fbaila contigo"));
				return;
			}
		}
		Map<String, Integer> marcas = Parcelas.cuenta(j.getUUID()).baile;
		List<ActionButton> botones = new ArrayList<>();
		for (Nivel n : Nivel.values()) {
			Integer mia = marcas.get(n.name());
			botones.add(boton("calvoscraft:fiesta/flecha_" + List.of("arriba", "der", "abajo").get(n.ordinal()), "&f&l" + n.nombre + (mia == null ? "" : " &7· &e" + Texto.numero(mia)), "&7" + n.dice + (mia == null ? "" : ". Tu mejor marca: " + Texto.numero(mia)), 210, orden("/fiesta bailar " + (n.ordinal() + 1))));
		}
		botones.add(Ventanas.discreto(boton("Mejores marcas", null, 210, orden("/fiesta marcas 1"))));
		Ventanas.abrir(
			j, "&6&lMáquina de baile", true, DialogAction.CLOSE,
			List.of(texto(Bedrock.es(j) ? "&fMuévete en la dirección de cada flecha cuando llegue arriba. &fPara dejarlo, agáchate."
				: "&fPulsa la tecla de moverte que indique cada flecha (&eW&f, &eA&f, &eS &fo &eD&f) cuando llegue arriba. Para dejarlo, pulsa &eShift&f."), texto("&fSi alguien elige la otra máquina antes de que empieces, bailaréis a la vez.")),
			List.of(), botones, Ventanas.abajo(boton("Cerrar", null, 120, null)), 1
		);
	}

	static void empezar(ServerPlayer j, int cual) {
		String junto = Fiesta.junto(j);
		if (!junto.startsWith("maquina") || cual < 1 || cual > Nivel.values().length) {
			j.sendSystemMessage(Texto.aviso("&eAcércate a una máquina de baile del Party Club Sahur y haz clic en ella."));
			return;
		}
		Maquina m = SalaFiestas.maquinas().get(junto.charAt(7) - '0');
		if (juega(j)) {
			return;
		}
		if (ocupada(m)) {
			Fiesta.encima(j, "&eEsta máquina está en uso. Prueba en la otra");
			return;
		}
		Partida p = new Partida(Nivel.values()[cual - 1]);
		PARTIDAS.add(p);
		entrar(j, p, m);
	}

	private static void entrar(ServerPlayer j, Partida p, Maquina m) {
		SalaFiestas.levantar(j);
		if (j.isPassenger()) {
			j.stopRiding();
		}
		Bailarin b = new Bailarin(j, m, p.notas);
		p.bailan.add(b);
		j.teleportTo((ServerLevel) j.level(), m.x, m.y + 0.0625, m.z, Set.of(), m.giro, 0, true);
		jaula(b, true);
		m.encender();
		MusicaFiesta.silencio(j);
	}

	private static void jaula(Bailarin b, boolean cerrada) {
		Jaula.poner(b.j, new AABB(b.maquina.x - 0.3, b.maquina.y, b.maquina.z - 0.3, b.maquina.x + 0.3, b.maquina.y + 2, b.maquina.z + 0.3), cerrada);
	}

	// --- Cada tic --------------------------------------------------------------------------------------------------

	static void tick() {
		for (Partida p : List.copyOf(PARTIDAS)) {
			tick(p);
			if (p.bailan.isEmpty()) {
				PARTIDAS.remove(p);
			}
		}
	}

	private static void tick(Partida p) {
		p.t++;
		for (Bailarin b : List.copyOf(p.bailan)) {
			boolean[] pulsa = teclas(b.j.getLastClientInput());
			boolean lejos = b.j.isRemoved() || !b.j.isAlive() || b.j.isPassenger() || b.j.distanceToSqr(b.maquina.x, b.maquina.y, b.maquina.z) > 2.5;
			if (lejos || pulsa[4] && !b.pulsa[4] && p.t > 10 - ESPERA) {
				dejar(p, b);
				if (!lejos) {
					Fiesta.encima(b.j, "&fHas dejado la partida");
				}
				continue;
			}
			if (p.t >= 0) {
				bailar(p, b, pulsa);
			}
			b.pulsa = pulsa;
		}
		if (p.t < 0 && -p.t % 20 == 0) {
			int faltan = -p.t / 20;
			for (Bailarin b : p.bailan) {
				Fiesta.grande(b.j, "&e&l" + faltan, comoSeJuega(b.j), 24);
				Fiesta.encima(b.j, comoSeSale(b.j));
				Fiesta.suena(b.j, SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, 1);
			}
		} else if (p.t == 0) {
			p.bailan.forEach(b -> {
				Fiesta.grande(b.j, "", "&a&l¡A bailar!", 14);
				Fiesta.encima(b.j, comoSeSale(b.j));
				MusicaFiesta.propia(b.j, p.nivel.tema);
			});
		} else if (p.t > p.notas.getLast().cuando + FIN) {
			terminar(p);
		}
	}

	/** Debajo de la cuenta atrás, con las teclas que tenga puestas cada uno. */
	private static Component comoSeJuega(ServerPlayer j) {
		if (Bedrock.es(j)) {
			return Texto.de("&fMuévete hacia donde apunte cada flecha cuando llegue arriba");
		}
		MutableComponent t = Texto.de("&fPulsa ");
		for (String tecla : List.of("left", "back", "forward", "right")) {
			t.append(Component.keybind("key." + tecla).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)).append(" ");
		}
		return t.append(Texto.de("&fcuando la flecha llegue arriba"));
	}

	private static Component comoSeSale(ServerPlayer j) {
		return Bedrock.es(j) ? Texto.de("&fPara salir, &eagáchate") : Texto.de("&fPara salir, pulsa ").append(Component.keybind("key.sneak").withStyle(ChatFormatting.YELLOW));
	}

	private static boolean[] teclas(Input i) {
		return new boolean[] {i.left(), i.backward(), i.forward(), i.right(), i.shift()};
	}

	private static void bailar(Partida p, Bailarin b, boolean[] pulsa) {
		// Lo que ve va con el retraso de su conexión, y lo que pulsa llega con otro tanto.
		int suyo = p.t - Math.min(TOPE, Math.round(b.j.connection.latency() / 50F)) - REACCION;
		for (Paso x : b.pasos) {
			if (x.hecho) {
				continue;
			}
			if (x.flecha != null) {
				x.flecha.tick();
			} else if (p.t >= x.nota.cuando - Maquina.SUBE - 1) {
				x.flecha = b.maquina.soltar(x.nota.calle);
			} else {
				break; // Van en orden.
			}
			if (suyo > x.nota.cuando + BIEN) {
				x.terminar();
				b.falladas++;
				b.racha = 0;
				marcador(b, "&cFallada");
			}
		}
		for (int calle = 0; calle < 4; calle++) {
			if (pulsa[calle] && !b.pulsa[calle]) {
				pisar(b, calle, suyo);
			}
		}
	}

	private static void pisar(Bailarin b, int calle, int t) {
		for (Paso x : b.pasos) {
			if (x.nota.cuando > t + BIEN) {
				return;
			}
			if (x.hecho || x.nota.calle != calle) {
				continue;
			}
			boolean justo = Math.abs(x.nota.cuando - t) <= PERFECTO;
			x.terminar();
			b.racha++;
			b.mejorRacha = Math.max(b.mejorRacha, b.racha);
			b.puntos += (justo ? 100 : 50) + 10 * Math.min(5, b.racha / 10);
			if (justo) {
				b.perfectas++;
			} else {
				b.buenas++;
			}
			Vec3 d = b.maquina.diana(calle);
			((ServerLevel) b.j.level()).sendParticles(justo ? ParticleTypes.WAX_ON : ParticleTypes.WAX_OFF, d.x, d.y, d.z, justo ? 5 : 3, 0.08, 0.08, 0.02, 0.2);
			marcador(b, justo ? "&a&lPerfecta" : "&eBien");
			return;
		}
	}

	private static void marcador(Bailarin b, String que) {
		Fiesta.encima(b.j, que + " &7· &f" + Texto.numero(b.puntos) + (b.racha > 1 ? " &7· &fRacha: &e" + b.racha : ""));
	}

	// --- Terminar --------------------------------------------------------------------------------------------------

	private static void dejar(Partida p, Bailarin b) {
		p.bailan.remove(b);
		b.pasos.forEach(Paso::terminar);
		b.maquina.apagar();
		MusicaFiesta.libre(b.j);
		if (!b.j.isRemoved() && !b.j.hasDisconnected()) {
			jaula(b, false);
		}
	}

	private static void terminar(Partida p) {
		List<Bailarin> todos = List.copyOf(p.bailan);
		for (Bailarin b : todos) {
			dejar(p, b);
			UUID id = b.j.getUUID();
			int antes = Parcelas.cuenta(id).baile.getOrDefault(p.nivel.name(), 0);
			if (b.puntos > antes) {
				Parcelas.cambiar(id, c -> c.baile.put(p.nivel.name(), b.puntos));
			}
			if (b.perfectas + b.buenas > 0) {
				Recorrido.hecho(b.j, Recorrido.Sello.FIESTA);
			}
			List<DialogBody> cuerpo = new ArrayList<>(List.of(Ventanas.cifras(
				new Ventanas.Cifra("Perfectas", String.valueOf(b.perfectas)), new Ventanas.Cifra("Bien", String.valueOf(b.buenas)), new Ventanas.Cifra("Falladas", String.valueOf(b.falladas)), new Ventanas.Cifra("Mejor racha", String.valueOf(b.mejorRacha))
			)));
			todos.stream().filter(o -> o != b).findFirst().ifPresent(o -> cuerpo.add(texto("&e" + o.j.getGameProfile().name() + " &fha conseguido &e" + Texto.numero(o.puntos) + " &fpuntos. " + (b.puntos > o.puntos ? "&a¡Has ganado!" : b.puntos == o.puntos ? "&fHabéis empatado." : "&fPide la revancha."))));
			cuerpo.add(texto(b.puntos > antes ? "&a¡Es tu mejor marca!" : "&fTu mejor marca es &e" + Texto.numero(antes) + "&f."));
			Fiesta.suena(b.j, b.puntos > antes ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6F, 1.2F);
			Ventanas.abrir(
				b.j, "&6&l" + Texto.numero(b.puntos) + " puntos", true, DialogAction.CLOSE, cuerpo, List.of(),
				List.of(Ventanas.principal(boton("&a&lOtra vez", "&7Nivel " + p.nivel.nombre.toLowerCase(), 150, orden("/fiesta bailar " + (p.nivel.ordinal() + 1)))), boton("Mejores marcas", null, 150, orden("/fiesta marcas " + (p.nivel.ordinal() + 1)))),
				Ventanas.abajo(boton("Cerrar", null, 120, null)), 2
			);
		}
	}

	static void marcas(ServerPlayer j, int cual) {
		if (cual < 1 || cual > Nivel.values().length) {
			return;
		}
		Nivel n = Nivel.values()[cual - 1];
		List<Map.Entry<UUID, Integer>> todas = Parcelas.cuentas().stream().filter(id -> Parcelas.cuenta(id).baile.containsKey(n.name())).map(id -> Map.entry(id, Parcelas.cuenta(id).baile.get(n.name())))
			.sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed()).toList();
		List<ActionButton> botones = new ArrayList<>();
		for (Nivel o : Nivel.values()) {
			if (o != n) {
				botones.add(boton("&f" + o.nombre, "&7Ver las de este nivel", 120, orden("/fiesta marcas " + (o.ordinal() + 1))));
			}
		}
		Ventanas.abrir(j, "&6&lMejores marcas · " + n.nombre, true, DialogAction.CLOSE, List.of(Ventanas.podio(j, "Puntos", todas)), List.of(), botones, boton("Cerrar", null, 100, null), 2);
	}

	static void salir(ServerPlayer j) {
		for (Partida p : PARTIDAS) {
			List.copyOf(p.bailan).stream().filter(b -> b.j == j).forEach(b -> dejar(p, b));
		}
	}

	static void cerrar() {
		for (Partida p : PARTIDAS) {
			List.copyOf(p.bailan).forEach(b -> dejar(p, b));
		}
		PARTIDAS.clear();
	}
}
