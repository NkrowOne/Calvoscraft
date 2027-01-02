package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.MaquinaMegaloot;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * La Megaloot: la máquina cara del Casino. Cada tirada da siempre algo, de uno de cinco niveles: monedas o, si ya lleva varias sin ninguno, quizá un objeto. Lo que se ve está en {@link MaquinaMegaloot}.
 * El premio se sortea al pagar y queda apuntado desde ese momento ({@link Caja}). Lo que devuelve lo comprueba herramientas/pruebas/casino_maquinas.py.
 */
public final class Megaloot {
	static final int PRECIO = 150;
	/** Con tantas tiradas seguidas sin un premio épico o mejor, la última lo es. La cuenta no se pierde de un día para otro. */
	static final int SEGURO = 40;
	/** Las tiradas que dan solo monedas antes de que pueda salir un objeto: así nadie se lleva diamantes por lo que cuesta una. Con cada objeto se vuelve a empezar; la cuenta tampoco se pierde de un día para otro. */
	static final int SOLO_MONEDAS = 3;

	/** Cabe siempre en un hueco del inventario. @param valor lo que cuesta conseguirlo, en monedas: solo para comparar los premios entre sí */
	record Premio(Item item, int cuantos, String nombre, int valor) {
		String texto() {
			return this.cuantos == 1 ? this.nombre : this.cuantos + " " + this.nombre;
		}
	}

	/** @param tono el de su rodillo, para la ventana @param veces de cada {@link #TODAS} @param monedas lo que da cuando no lleva un objeto ({@link #SOLO_MONEDAS}); cuando puede llevarlo, la mitad de las veces */
	record Nivel(String nombre, String color, int tono, int veces, int monedas, List<Premio> objetos) {
		MutableComponent titulo() {
			return Component.literal(this.nombre).withColor(this.tono);
		}
	}

	private static final int TODAS = 1000;
	static final List<Nivel> NIVELES = List.of(
		new Nivel("Común", "&f", 0xC9CCD6, 570, 35, List.of(new Premio(Items.IRON_INGOT, 16, "lingotes de hierro", 32), new Premio(Items.GOLD_INGOT, 8, "lingotes de oro", 32), new Premio(Items.ENDER_PEARL, 4, "perlas de ender", 30))),
		new Nivel("Raro", "&a", 0x58C47A, 280, 90, List.of(new Premio(Items.DIAMOND, 2, "diamantes", 80), new Premio(Items.EMERALD, 8, "esmeraldas", 80), new Premio(Items.GOLDEN_APPLE, 1, "manzana dorada", 90))),
		new Nivel("Muy raro", "&b", 0x5AA9F2, 110, 225, List.of(new Premio(Items.DIAMOND, 5, "diamantes", 200), new Premio(Items.SHULKER_SHELL, 3, "caparazones de shulker", 202), new Premio(Items.EXPERIENCE_BOTTLE, 16, "frascos con experiencia", 270))),
		new Nivel("Épico", "&d", 0xC07AF0, 35, 750, List.of(new Premio(Items.TOTEM_OF_UNDYING, 1, "tótem de la inmortalidad", 1350), new Premio(Items.ENCHANTED_GOLDEN_APPLE, 1, "manzana dorada encantada", 450), new Premio(Items.NETHERITE_INGOT, 1, "lingote de netherita", 450))),
		new Nivel("Legendario", "&6", 0xFFCC4D, 5, 5000, List.of(new Premio(Items.ELYTRA, 1, "élitros", 5000), new Premio(Items.NETHERITE_BLOCK, 1, "bloque de netherita", 4500)))
	);
	private static final int EPICO = MaquinaMegaloot.EPICO;

	/** Las notas de las coronas, una por rodillo. */
	private static final int[] NOTAS = {-5, 0, 4, 7, 12};
	/** Las monedas que saltan del cofre. */
	private static final int[] SALTAN = {5, 9, 14, 22, 28};

	private static final Map<MaquinaMegaloot, Tirada> TIRADAS = new LinkedHashMap<>();

	private static final class Tirada {
		final UUID quien;
		final int nivel;
		/** null si son monedas. */
		final Premio premio;
		/** Las tiradas que le quedan de solo monedas después de esta. */
		final int faltan;
		final Caja.Jugada caja;
		int t;

		Tirada(UUID quien, int nivel, Premio premio, int faltan, Caja.Jugada caja) {
			this.quien = quien;
			this.nivel = nivel;
			this.premio = premio;
			this.faltan = faltan;
			this.caja = caja;
		}

		String texto() {
			return this.premio != null ? this.premio.texto() : "¤" + Texto.numero(NIVELES.get(this.nivel).monedas);
		}
	}

	private Megaloot() {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (MaquinaMegaloot m : MaquinaMegaloot.todas()) {
			if (m.es(p.getX(), p.getY(), p.getZ())) {
				return j -> Maquinas.tocar(j, "megaloot", m.tabla(j, p.getY()), () -> tirar(j, m), Megaloot::ventana);
			}
		}
		return null;
	}

	/** Desde el botón de la ventana: en la que tenga delante. */
	static void jugar(ServerPlayer j) {
		MaquinaMegaloot m = Maquinas.masCerca(j, MaquinaMegaloot.todas(), MaquinaMegaloot::delante);
		if (Maquinas.cerca(j, m == null ? null : m.delante(), "una Megaloot")) {
			tirar(j, m);
		}
	}

	/** @param sin las tiradas que lleva sin un premio épico o mejor */
	private static int sortear(int sin) {
		int n = Azar.SORTEO.nextInt(TODAS), nivel = 0;
		while (n >= NIVELES.get(nivel).veces) {
			n -= NIVELES.get(nivel++).veces;
		}
		return sin + 1 >= SEGURO ? Math.max(nivel, EPICO) : nivel;
	}

	/** Las tiradas que le quedan de solo monedas: con 0, la siguiente puede llevar un objeto. */
	private static int faltan(ServerPlayer j) {
		return Math.max(0, SOLO_MONEDAS - Parcelas.cuenta(j.getUUID()).megalootMonedas);
	}

	private static void tirar(ServerPlayer j, MaquinaMegaloot m) {
		Tirada otra = TIRADAS.get(m);
		if (otra != null) {
			Maquinas.ensenar(j, otra.quien.equals(j.getUUID()) ? "&eEspera a que termine tu tirada" : "&eEsta máquina está en uso. Prueba en otra");
			return;
		}
		int n = sortear(Parcelas.cuenta(j.getUUID()).megalootSin), faltan = faltan(j);
		Nivel nivel = NIVELES.get(n);
		Premio premio = faltan > 0 || Azar.SORTEO.nextBoolean() ? null : nivel.objetos.get(Azar.SORTEO.nextInt(nivel.objetos.size()));
		Caja.Jugada caja = Caja.abrir(j, "Megaloot", PRECIO, premio == null ? nivel.monedas : 0);
		if (caja == null) {
			return;
		}
		if (premio != null) {
			caja.objeto(premio.item, premio.cuantos);
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.megalootSin = n >= EPICO ? 0 : c.megalootSin + 1;
			c.megalootMonedas = premio != null ? 0 : Math.min(c.megalootMonedas + 1, SOLO_MONEDAS);
		});
		Caja.alBote(PRECIO);
		TIRADAS.put(m, new Tirada(j.getUUID(), n, premio, faltan(j), caja));
		m.pagar(Maquinas.nivel(), j.getUUID(), Maquinas.entran(PRECIO));
		Maquinas.cifras(-PRECIO, 0.9F, m.junto(), m.rumbo(), 30);
		m.tirar(MaquinaMegaloot.caras(n, Azar.SORTEO::nextInt), n, premio == null ? null : new ItemStack(premio.item));
		SonidoSuerte.callar(j, "mega_premio_0", "mega_premio_1", "mega_premio_2", "mega_premio_3", "mega_premio_4");
		sonar(m, j.getUUID(), "mega_cierra", 0.9F, 1, SoundEvents.CHEST_CLOSE);
	}

	private static void sonar(MaquinaMegaloot m, UUID quien, String cual, float volumen, float tono, SoundEvent siNo) {
		SonidoSuerte.sonar(m.delante(), quien, cual, volumen, tono, siNo);
	}

	static void tick() {
		TIRADAS.entrySet().removeIf(e -> tick(e.getKey(), e.getValue()));
	}

	/** @return si ha terminado */
	private static boolean tick(MaquinaMegaloot m, Tirada t) {
		int n = t.t++, rodillo = m.para(n), abre = m.abre(), ensena = abre + MaquinaMegaloot.ASOMA, da = ensena + MaquinaMegaloot.QUEDA[t.nivel];
		m.tick(Maquinas.nivel());
		if (rodillo >= 0) {
			boolean corona = rodillo <= t.nivel;
			sonar(m, t.quien, corona ? "mega_corona" : "mega_falla", corona ? 0.9F : 0.5F, corona ? Maquinas.nota(NOTAS[rodillo]) : 1, corona ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_BASS.value());
			if (corona && rodillo < MaquinaMegaloot.RODILLOS - 1) { // El siguiente aún puede subir el premio.
				sonar(m, t.quien, "mega_sube_" + (rodillo + 1), 0.6F, 1, null);
			}
		}
		if (n == m.tiembla() && n < abre) {
			sonar(m, t.quien, "mega_tiembla", 1, 1, SoundEvents.ENDER_CHEST_OPEN);
		}
		if (n == abre) {
			sonar(m, t.quien, "mega_abre", 0.9F, 1, SoundEvents.CHEST_OPEN);
			sonar(m, t.quien, "mega_premio_" + t.nivel, t.nivel >= EPICO ? 1 : 0.85F, 1, t.nivel >= EPICO ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP);
			m.chispas(Maquinas.nivel(), t.premio == null ? Items.GOLD_NUGGET : t.premio.item);
			if (t.premio == null) {
				m.soltar(Maquinas.nivel(), t.quien, SALTAN[t.nivel]);
			}
		}
		if (n == ensena) {
			ensenar(m, t);
		}
		if (n > ensena && n < da && t.nivel >= EPICO && n % 10 == 0) {
			m.centellea(Maquinas.nivel());
		}
		if (n == da) {
			dar(t);
		}
		return n >= m.termina();
	}

	private static void ensenar(MaquinaMegaloot m, Tirada t) {
		Nivel nivel = NIVELES.get(t.nivel);
		String que = t.premio == null ? "+" + Texto.numero(nivel.monedas) + "¤" : mayuscula(t.premio.texto());
		float tamano = t.nivel >= EPICO ? 1.3F : 1.1F;
		Maquinas.cartel(nivel.color + "&l" + nivel.nombre + "\n&f" + que, tamano, m.letrero(tamano), m.rumbo(), MaquinaMegaloot.QUEDA[t.nivel] + 6);
		ServerPlayer j = Maquinas.jugador(t.quien);
		if (j != null) {
			Maquinas.ensenar(j, nivel.color + "Premio " + nivel.nombre.toLowerCase(Locale.ROOT) + ": &e" + t.texto() + (t.premio != null ? "" : t.faltan == 0 ? "&f. En la próxima puede salir un objeto" : "&f. Podrás ganar objetos tras " + (t.faltan == 1 ? "una tirada más" : t.faltan + " tiradas más")));
		}
		if (t.premio == null) {
			Casino.premio(t.quien, "Megaloot", nivel.monedas, m.encima(), m.rumbo());
		} else {
			Casino.premio(t.quien, "Megaloot", t.premio.item, t.premio.cuantos, t.premio.texto(), t.premio.valor, m.encima(), m.rumbo());
		}
	}

	private static void dar(Tirada t) {
		t.caja.pagar();
	}

	private static String mayuscula(String s) {
		return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
	}

	// --- La ventana ------------------------------------------------------------------------------------------------------

	/** De cada cien, con un decimal si hace falta: «3,5 %». Las que no llegan a una de cada mil, con dos. */
	static String porcentaje(double parte) {
		double p = parte < 0.001 ? Math.round(parte * 10000) / 100.0 : Math.round(parte * 1000) / 10.0;
		return (p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p).replace('.', ',')) + " %";
	}

	/** Su dibujo en Minecraft. */
	private static String dibujo(Item i) {
		return i == Items.ENCHANTED_GOLDEN_APPLE ? "item/golden_apple" : (i instanceof BlockItem ? "block/" : "item/") + BuiltInRegistries.ITEM.getKey(i).getPath();
	}

	static void ventana(ServerPlayer j) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (Nivel n : NIVELES) {
			String objetos = Bedrock.es(j) ? mayuscula(n.objetos.stream().map(Premio::texto).collect(Collectors.joining(", ")))
				: n.objetos.stream().map(p -> mayuscula(p.texto())).collect(Collectors.joining(", "));
			filas.add(List.of(
				n.titulo(), Texto.de("&f" + porcentaje((double) n.veces / TODAS)), Texto.de("&e¤" + Texto.numero(n.monedas)),
				Marca.poner(Texto.de("&f" + objetos), "celda;premios=" + n.objetos.stream().map(p -> dibujo(p.item)).collect(Collectors.joining(",")))
			));
		}
		int van = Parcelas.cuenta(j.getUUID()).megalootSin, faltan = SEGURO - van, monedas = faltan(j);
		List<DialogBody> cuerpo = List.of(
			texto("&fCada corona seguida sube el premio un nivel. " + (monedas == 0 ? "La mitad de los cofres lleva monedas y la otra mitad, un objeto."
				: (monedas == 1 ? "La próxima tirada da" : "Las " + monedas + " próximas tiradas dan") + " monedas. Después, la mitad de los cofres lleva un objeto.")),
			Ventanas.vista("mega", "objetos=" + monedas, Ventanas.tabla("Nivel:104,Probabilidad:92,Monedas:78,Objetos", filas)),
			Ventanas.cartel("clasica", "Premio " + NIVELES.getLast().nombre.toLowerCase(Locale.ROOT), NIVELES.getLast().monedas, Maquinas.monedas(j),
				new Ventanas.Cifra("Premio épico o legendario asegurado", faltan == 1 ? "en la próxima" : "en " + faltan + " tiradas").marca("titulo=Premio asegurado;van=" + van + "/" + SEGURO).nota("Épico o legendario"))
		);
		Maquinas.ventana(j, "Megaloot", "mega", cuerpo, PRECIO, "/casino megaloot");
	}
}
