package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** El menú de Ivy. El dibujo sale de herramientas/generar_menu_ivy.py. */
public final class MenuIvy {
	private static final int ESPERA_CURA = 5 * 60 * 20;

	private static final Map<UUID, Integer> CURA = new HashMap<>();
	private static final Lamina LAMINA = new Lamina("menu_ivy.json", "menu");
	private static final int COLOR = Titulos.color("ivy");
	private static final Map<Item, String> NOMBRES = Map.of(
		Items.BREAD, "panes", Items.IRON_INGOT, "lingotes de hierro", Items.EXPERIENCE_BOTTLE, "frascos con experiencia", Items.GOLD_INGOT, "lingotes de oro", Items.GOLDEN_CARROT, "zanahorias doradas",
		Items.DIAMOND, "diamantes", Items.NETHERITE_SCRAP, "restos de netherita"
	);

	private MenuIvy() {
	}

	public static void abrir(ServerPlayer j) {
		Botonera.mostrar(j, saludo(j), (id, inventario) -> new Botones(id, inventario, j));
	}

	private static String saludo(ServerPlayer j) {
		UUID id = j.getUUID();
		if (Economia.pendiente(id)) {
			return Monumento.fiesta(Economia.hoy()) ? "Tu regalo de hoy es doble." : "Tu regalo de hoy está listo.";
		}
		if (!Encargos.cobrado(id) && Encargos.llevo(j) >= Encargos.hoy().cuanto()) {
			return "Encargo completado. Recógelo.";
		}
		int racha = Parcelas.cuenta(id).racha;
		return racha >= 3 ? racha + " días seguidos. ¡Enhorabuena!" : "¿En qué puedo ayudarte?";
	}

	private static Component titulo(ServerPlayer j, String frase) {
		UUID id = j.getUUID();
		String monedas = String.valueOf(Parcelas.cuenta(id).monedas);
		if (!PaqueteRecursos.tiene(j)) {
			return Texto.de("&5&lIvy &8· &0¤" + monedas);
		}
		Encargos.Encargo e = Encargos.hoy();
		int llevo = Encargos.cobrado(id) ? e.cuanto() : Encargos.llevo(j);
		String cuenta = Encargos.cobrado(id) ? "Hecho" : llevo >= e.cuanto() ? "Listo" : llevo + "/" + e.cuanto();
		return cabecera(j, frase)
			.append(LAMINA.pieza(LAMINA.datos.get("principal").getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.get(Economia.pendiente(id) ? "recoger" : "vuelve").getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("progreso").get(llevo * 10 / e.cuanto()).getAsString()))
			.append(LAMINA.escribir("encargo", 6.4, 30, e.que(), 0xDCE4F7))
			.append(LAMINA.escribir("cuenta", 6.4, 30, cuenta, llevo >= e.cuanto() ? 0x7FE09A : 0xA5B4D4))
			.append(LAMINA.escribir("paga", 10, 142, String.valueOf(Encargos.PAGA), 0xFFD66E))
			.append(Pie.rotulo("Otras ayudas", ""))
			.append(parcelas(id)).append(cura(j))
			.append(Pie.tercio(true, 0, Pie.OTRO, "Salvaje", COLOR)).append(Pie.tercio(true, 1, Pie.OTRO, "Combates", COLOR)).append(Pie.tercio(true, 2, Pie.OTRO, "Ayuda", COLOR));
	}

	/** La de los demás menús, con su retrato. */
	private static MutableComponent cabecera(ServerPlayer j, String frase) {
		return MenuMisiones.cabecera(j, 45, frase, 126, COLOR, Titulos.escena("ivy"), true).append(LAMINA.pieza(LAMINA.datos.get("busto").getAsString())).append(MenuMisiones.titular(j, 45, "Ivy"));
	}

	/** Qué parcela viene ahora y cuánto cuesta. */
	private static Component parcelas(UUID id) {
		Plano.Tamano falta = Parcelas.siguiente(id);
		if (falta == null) {
			return Component.empty().append(LAMINA.escribir("detalle0", 6.4, 30, "Ya tienes", 0xA5B4D4)).append(LAMINA.escribir("detalle1", 6.4, 30, "las tres", 0xA5B4D4));
		}
		return Component.empty().append(LAMINA.escribir("detalle0", 6.4, 30, "Parcela " + falta.nombre.toLowerCase(), 0xA5B4D4))
			.append(LAMINA.escribir("detalle2", 8, 30, falta.precio == 0 ? "Gratis" : "¤" + Texto.numero(falta.precio), falta.precio == 0 ? 0x7FE09A : 0xFFD66E));
	}

	private static Component cura(ServerPlayer j) {
		int falta = CURA.getOrDefault(j.getUUID(), 0) - CalvosCraft.servidor().getTickCount();
		return Component.empty().append(LAMINA.escribir("detalle0", 6.4, 114.5, "Vida y hambre", 0xA5B4D4))
			.append(LAMINA.escribir("detalle2", 8, 114.5, falta > 0 ? "En " + (falta / 1200 + 1) + " min" : "Gratis", falta > 0 ? 0xA5B4D4 : 0x7FE09A));
	}

	/** Un premio: el objeto que lo enseña, cuánto y de qué. */
	private record Pieza(ItemStack icono, int cuanto, String que) {
	}

	private static List<Pieza> piezas(Economia.Regalo r) {
		List<Pieza> l = new ArrayList<>();
		l.add(new Pieza(new ItemStack(Items.GOLD_INGOT), r.monedas(), "monedas"));
		if (r.fichas() > 0) {
			l.add(new Pieza(new ItemStack(Items.NAME_TAG), r.fichas(), r.fichas() == 1 ? "tirada gratis" : "tiradas gratis"));
		}
		r.objetos().forEach(i -> l.add(new Pieza(i.copy(), i.getCount(), NOMBRES.getOrDefault(i.getItem(), "?"))));
		return l;
	}

	/** Lo recibido, premio a premio, en el sitio de la semana y las tarjetas. */
	private static Component titulo(ServerPlayer j, Economia.Recibo r) {
		int saldo = Parcelas.cuenta(j.getUUID()).monedas;
		if (!PaqueteRecursos.tiene(j)) {
			return Texto.de("&5&l" + r.motivo().split(" ")[0] + " &8· &0+¤" + r.regalo().monedas());
		}
		List<Pieza> piezas = piezas(r.regalo());
		MutableComponent t = cabecera(j, r.frase()).append(LAMINA.pieza(LAMINA.datos.get("recibo").getAsString()));
		LAMINA.datos.getAsJsonArray("premios").get(piezas.size() - 1).getAsJsonArray().forEach(x -> t.append(LAMINA.pieza(x.getAsString())));
		t.append(LAMINA.centrar("recibo_titulo", 9.6, 88, r.titulo(), r.extra() ? 0xFFD66E : 0xFFFFFF))
			.append(Pie.rotulo("Tu monedero", ""))
			.append(LAMINA.escribir("recibo_saldo", 14, 52, Texto.numero(saldo), 0xFFD66E))
			.append(LAMINA.escribir("recibo_pie", 6.8, 62, r.pie(), 0xDCE4F7))
			.append(Pie.solo(true, Pie.ACEPTAR, "Continuar"));
		for (int i = 0; i < piezas.size(); i++) {
			Pieza p = piezas.get(i);
			int x = 88 + (2 * i - piezas.size() + 1) * 18;
			t.append(LAMINA.centrar("recibo_cuanto", 8.6, x, "+" + p.cuanto, 0xFFD66E));
			List<String> que = LAMINA.partir(p.que, 5.6, 32);
			for (int k = 0; k < Math.min(2, que.size()); k++) {
				t.append(LAMINA.centrar("recibo_que" + k, 5.6, x, que.get(k), 0xDCE4F7));
			}
		}
		return t;
	}

	/** Lo recibido, en una frase: «50 monedas y 16 panes». */
	static String lista(Economia.Recibo r) {
		List<String> l = piezas(r.regalo()).stream().map(p -> p.que.equals("monedas") ? "&e¤" + p.cuanto : "&e" + p.cuanto + " " + p.que).toList();
		return l.size() == 1 ? l.getFirst() : String.join("&f, ", l.subList(0, l.size() - 1)) + " &fy " + l.getLast();
	}

	/** Queda escrito en el chat, por si se cierra el menú sin leerlo. */
	static void apuntar(ServerPlayer j, Economia.Recibo r) {
		ivy(j, r.motivo() + ": " + lista(r) + "&f. " + r.donde() + "Ahora tienes &e¤" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas) + "&f.");
	}

	private static final class Botones extends Botonera {
		/** Lo que se acaba de cobrar, mientras se enseña. */
		private Economia.Recibo recibo;

		Botones(int id, Inventory inventario, ServerPlayer j) {
			super(id, inventario, j);
			this.colocar();
		}

		// --- Con el modpack, su ventana (cliente/IvyPropia.java) ---

		@Override
		protected boolean enVentana() {
			return true;
		}

		@Override
		protected VentanaDeMenu ventana(String frase) {
			ServerPlayer j = this.jugador;
			UUID id = j.getUUID();
			VentanaDeMenu v = new VentanaDeMenu(j, "ivy", "ivy", "Ivy").dato("monedas", Parcelas.cuenta(id).monedas);
			if (this.recibo != null) {
				Economia.Recibo r = this.recibo;
				List<Pieza> l = piezas(r.regalo());
				for (int i = 0; i < l.size(); i++) {
					Pieza q = l.get(i);
					v.cosa("r" + i, q.que, null, q.icono.is(Items.NAME_TAG) ? con(q.icono.copy(), "premio_tirada") : i == 0 ? con(q.icono.copy(), "premio_monedas") : q.icono.copyWithCount(1), VentanaDeMenu.marca("cuanto", q.cuanto), List.of());
				}
				return v.dato("habla", r.frase()).dato("recibo", r.titulo()).dato("pie", r.pie()).dato("extra", r.extra() ? 1 : 0).hace("continuar", () -> {
					this.recibo = null;
					this.contestar(saludo(j));
				});
			}
			v.dato("habla", frase.isEmpty() ? saludo(j) : frase);
			boolean hay = Economia.pendiente(id);
			int dia = Economia.diaDeRacha(id), primero = dia - (dia - 1) % 7;
			v.dato("dia", dia).dato("regalo", hay ? 1 : 0);
			for (int i = 0; i < 7; i++) {
				int d = primero + i;
				long fecha = Economia.hoy() + d - dia;
				Economia.Regalo r = Economia.regalo(id, d, fecha);
				List<Pieza> l = piezas(r);
				Pieza gordo = l.getLast();
				v.cosa("d" + i, "Día " + d, sinColor(String.join(", ", premios(r))), gordo.icono.is(Items.NAME_TAG) ? con(gordo.icono.copy(), "premio_tirada") : gordo.icono.copyWithCount(1), VentanaDeMenu.marcas(
					"semana", d, "gana", r.monedas(), "uds", gordo.cuanto, "doble", Monumento.fiesta(fecha) ? 1 : null, "estado", d < dia || d == dia && !hay ? "hecho" : d == dia ? "hoy" : "luego"
				), List.of(this::regalo));
			}
			Encargos.Encargo e = Encargos.hoy();
			boolean cobrado = Encargos.cobrado(id);
			int llevo = cobrado ? e.cuanto() : Encargos.llevo(j);
			v.cosa("encargo", e.que(), null, Encargos.dibujo(), VentanaDeMenu.marcas(
				"lleva", Texto.numero(llevo) + " de " + Texto.numero(e.cuanto()) + e.unidad(), "lleno", 100 * llevo / e.cuanto(), "paga", Encargos.PAGA, "estado", cobrado ? "hecho" : llevo >= e.cuanto() ? "listo" : "curso"
			), List.of(() -> this.cobrar(Encargos.cobrar(j), Encargos.estado(j))));
			Plano.Tamano falta = Parcelas.siguiente(id);
			v.dato("parcela", falta == null ? "Ya tienes las tres" : "Siguiente: " + falta.nombre.toLowerCase());
			if (falta != null) {
				v.dato("cuesta", falta.precio);
			}
			int espera = CURA.getOrDefault(id, 0) - CalvosCraft.servidor().getTickCount();
			return v.dato("cura", espera > 0 ? espera / 1200 + 1 : 0).hace("cura", () -> this.hacer(MenuIvy::curar)).hace("parcelas", () -> this.irse(Ventanas::parcelas))
				.hace("salvaje", () -> this.irse(Salvaje::viajar)).hace("combates", () -> this.irse(Ventanas::calvas)).hace("ayuda", () -> this.irse(Ventanas::ayuda));
		}

		// --- En Bedrock, con el mismo reparto que una tienda ---

		private static final String ICONO = "ui/calvos/boton/";

		@Override
		protected Aspecto aspecto(String frase) {
			if (!this.tactil) {
				return null;
			}
			ServerPlayer j = this.jugador;
			if (this.recibo != null) {
				return this.recibido(j, this.recibo);
			}
			UUID id = j.getUUID();
			Aspecto l = Aspecto.taquilla(j, "ivy", "Ivy", frase.isEmpty() ? saludo(j) : frase);
			boolean hay = Economia.pendiente(id);
			int dia = Economia.diaDeRacha(id), luego = hay ? dia : dia + 1;
			Aspecto.Toque recoger = new Aspecto.Toque(Aspecto.Papel.ORO, "Recoger el regalo", this::regalo);
			l.articulo(hay ? 't' : 'x', hay ? "Listo" : "Hecho", "Regalo de hoy", ICONO + "regalo", List.of(
				linea("&f" + (hay ? "Hoy: " : "Mañana: ") + String.join("&f, ", premios(Economia.regalo(id, luego, Economia.hoy() + luego - dia)))),
				linea(dia == 1 ? "&7Vuelve cada día: el regalo mejora" : "&7Llevas " + dia + " días seguidos")
			), hay ? List.of(recoger) : List.of(), true);

			Encargos.Encargo e = Encargos.hoy();
			boolean cobrado = Encargos.cobrado(id);
			int llevo = cobrado ? e.cuanto() : Encargos.llevo(j);
			boolean listo = !cobrado && llevo >= e.cuanto();
			l.articulo(listo ? 't' : 'x', cobrado ? "Hecho" : listo ? "Listo" : 100 * llevo / e.cuanto() + " %", "Encargo del día", Formularios.imagen(j, Encargos.dibujo()), List.of(
				linea("&f" + e.que()), linea(cobrado ? "&aCompletado" : "&7Llevas " + Texto.numero(llevo) + " de " + Texto.numero(e.cuanto()) + e.unidad()), linea("&7Recompensa: &e¤" + Encargos.PAGA)
			), listo ? List.of(new Aspecto.Toque(Aspecto.Papel.ORO, "Recoger la recompensa", () -> this.cobrar(Encargos.cobrar(j), Encargos.estado(j)))) : List.of(), !hay && listo);

			l.directo(ICONO + "parcela", "Mis parcelas", () -> this.irse(Ventanas::parcelas))
				.directo(Formularios.imagen(j, new ItemStack(Items.GOLDEN_APPLE)), "Cúrame", () -> this.hacer(MenuIvy::curar))
				.directo(ICONO + "salvaje", "Mundo salvaje", () -> this.irse(Salvaje::viajar))
				.directo(ICONO + "clasificacion", "Combates", () -> this.irse(Ventanas::calvas))
				.directo(ICONO + "ivy", "Pregúntame", () -> this.irse(Ventanas::ivy))
				.directo(ICONO + "ayuda", "Ayuda", () -> this.irse(Ventanas::ayuda));

			int primero = dia - (dia - 1) % 7;
			for (int d = primero; d < primero + 7; d++) {
				long fecha = Economia.hoy() + d - dia;
				Economia.Regalo r = Economia.regalo(id, d, fecha);
				boolean hecho = d < dia || d == dia && !hay, hoy = d == dia && hay;
				l.articulo(hecho ? 'x' : hoy ? 't' : 'a', hecho ? "Hecho" : hoy ? "Listo" : "+" + Texto.numero(r.monedas()), "Día " + d, dibujo(j, piezas(r).getLast()), lineas(r, Monumento.fiesta(fecha)), hoy ? List.of(recoger) : List.of(), false);
			}
			return l;
		}

		/** Lo que se acaba de recoger, en el estante. */
		private Aspecto recibido(ServerPlayer j, Economia.Recibo r) {
			List<Aspecto.Toque> sigue = List.of(new Aspecto.Toque(Aspecto.Papel.ORO, "Continuar", () -> {
				this.recibo = null;
				this.contestar(saludo(j));
			}));
			Aspecto l = Aspecto.taquilla(j, "ivy", "Ivy", r.frase()).entrada(r.titulo(), ICONO + "regalo", List.of(linea("&f" + lista(r)), linea("&a" + r.pie())), sigue);
			for (Pieza p : piezas(r.regalo())) {
				boolean monedas = p.que.equals("monedas");
				l.articulo(monedas ? 'a' : 't', "+" + Texto.numero(p.cuanto), Character.toUpperCase(p.que.charAt(0)) + p.que.substring(1), dibujo(j, p), List.of(linea("&7Ya es tuyo")), sigue, false);
			}
			return l;
		}

		private static String dibujo(ServerPlayer j, Pieza p) {
			return Formularios.imagen(j, p.icono.is(Items.NAME_TAG) ? con(p.icono.copy(), "premio_tirada") : p.que.equals("monedas") ? con(p.icono.copy(), "premio_monedas") : p.icono.copyWithCount(1));
		}

		private static List<Component> lineas(Economia.Regalo r, boolean doble) {
			List<Component> l = new ArrayList<>();
			if (doble) {
				l.add(linea("&6Regalo doble"));
			}
			for (String s : premios(r)) {
				l.add(linea(s));
			}
			return l;
		}

		private static String sinColor(String t) {
			return t.replaceAll("&[0-9a-fk-or]", "");
		}

		@Override
		protected Component titulo(String frase) {
			return this.recibo != null ? MenuIvy.titulo(this.jugador, this.recibo) : MenuIvy.titulo(this.jugador, frase);
		}

		@Override
		protected void decir(String frase) {
			// El recibo ya se apunta en el chat.
			if (this.recibo == null) {
				ivy(this.jugador, frase);
			}
		}

		@Override
		protected String alVolver() {
			return saludo(this.jugador);
		}

		/** Enseña lo cobrado; si no había nada que cobrar, lo dice Ivy. */
		private void cobrar(Economia.Recibo r, String sino) {
			this.recibo = r;
			if (r != null) {
				apuntar(this.jugador, r);
			}
			this.contestar(r != null ? r.frase() : sino);
		}

		private void regalo() {
			this.cobrar(Economia.recoger(this.jugador), "Ya has recogido el regalo de hoy.");
		}

		private void ensenar() {
			List<Pieza> piezas = piezas(this.recibo.regalo());
			for (int i = 0; i < piezas.size(); i++) {
				Pieza p = piezas.get(i);
				ItemStack icono = icono(p.icono.getItem(), "&e" + p.cuanto + " " + p.que);
				if (!this.dibujado && !this.tactil) {
					// Un montón no pasa de 64: las monedas ya van en el título.
					icono.setCount(i == 0 ? 1 : p.cuanto);
				} else if (i == 0) {
					con(icono, "premio_monedas");
				} else if (p.icono.is(Items.NAME_TAG)) {
					con(icono, "premio_tirada");
				}
				this.poner((this.entero() ? 31 : 22) + 2 * i - piezas.size() + 1, this.callado(icono));
			}
			if (!this.dibujado) {
				this.getContainer().setItem(4, icono(Items.CHEST, (this.recibo.extra() ? "&6&l" : "&f&l") + this.recibo.titulo()));
				this.getContainer().setItem(39, icono(Items.CLOCK, "&a" + this.recibo.pie()));
				this.getContainer().setItem(41, icono(Items.GOLD_BLOCK, "&fTienes &e¤" + Texto.numero(Parcelas.cuenta(this.jugador.getUUID()).monedas)));
			}
			this.boton(this.pie(), 9, 1, this.callado(icono(Items.DYE.pick(DyeColor.LIME), "&a&lContinuar")), x -> this.irse(MenuIvy::abrir));
		}

		private void hacer(Function<ServerPlayer, String> accion) {
			this.contestar(accion.apply(this.jugador));
		}

		@Override
		protected void rellenar() {
			ServerPlayer j = this.jugador;
			UUID quien = j.getUUID();
			if (this.recibo != null) {
				this.ensenar();
				return;
			}
			this.semana();
			boolean pendiente = Economia.pendiente(quien);
			if (pendiente) {
				this.boton(19, 7, 1, this.callado(icono(Items.CHEST, "&6&lRecoger el regalo de hoy")), x -> this.regalo(), 25, 55, 126, 16);
			}
			// Sin el dibujo, cada botón es una casilla y no puede haber dos en la misma.
			boolean entero = this.entero();
			Encargos.Encargo e = Encargos.hoy();
			boolean cobrado = Encargos.cobrado(quien);
			this.boton(
				27, entero ? 9 : 3, entero ? 3 : 2,
				icono(
					Items.WRITABLE_BOOK, "&6&lEncargo del día", "&f" + e.que(), "&7Recompensa: &e¤" + Encargos.PAGA,
					cobrado ? "&aCompletado" : "&7Progreso: &f" + Encargos.llevo(j) + "&7 de &f" + e.cuanto() + e.unidad()
				),
				x -> this.cobrar(Encargos.cobrar(j), Encargos.estado(j)), 5, 79, 166, 45.3
			);
			Plano.Tamano falta = Parcelas.siguiente(quien);
			this.boton(
				entero ? FICHA : 30, entero ? 5 : 3, entero ? 3 : 2,
				icono(
					Items.GRASS_BLOCK, "&a&lMis parcelas",
					falta == null ? "&7Ya tienes las tres parcelas" : falta.precio == 0 ? "&7La primera es gratis" : "&7Siguiente: &f" + falta.nombre + "&7, &e¤" + falta.precio
				),
				x -> this.irse(Ventanas::parcelas), 5, 139.5, 81.5, 53.5
			);
			this.boton(entero ? FICHA + 5 : 33, entero ? 4 : 3, entero ? 3 : 2, icono(Items.GOLDEN_APPLE, "&c&lCúrame", "&7Recupera vida y hambre", "&7Cada 5 minutos"), x -> this.hacer(MenuIvy::curar), 89.5, 139.5, 81.5, 53.5);
			if (entero) {
				this.icono(36, new ItemStack(Items.WRITABLE_BOOK));
				this.icono(FICHA + 9, con(new ItemStack(Items.GRASS_BLOCK), "chico/tarjeta_grass_block"));
				this.icono(FICHA + 14, con(new ItemStack(Items.GOLDEN_APPLE), "chico/tarjeta_golden_apple"));
			}
			int pie = this.pie();
			this.boton(pie, 3, 1, icono(Items.SPYGLASS, "&b&lMundo salvaje", "&7Un lugar aleatorio para explorar", "&cHay PvP"), x -> this.irse(Salvaje::viajar));
			this.boton(pie + 3, 3, 1, icono(Items.IRON_SWORD, "&6&lCombates", "&7Clasificación de combates entre jugadores"), x -> this.irse(Ventanas::calvas));
			this.boton(pie + 6, 3, 1, icono(Items.BOOK, "&d&lAyuda", "&7Guía de opciones del servidor"), x -> this.irse(Ventanas::ayuda));
		}

		/** La semana de regalos: lo cobrado, el de hoy y lo que viene. */
		private void semana() {
			UUID quien = this.jugador.getUUID();
			boolean hay = Economia.pendiente(quien);
			int dia = Economia.diaDeRacha(quien);
			int primero = dia - (dia - 1) % 7;
			if (this.tactil) {
				// Siete casillas no caben en un móvil: la semana, en una línea, y lo próximo.
				StringBuilder s = new StringBuilder();
				for (int d = primero; d < primero + 7; d++) {
					s.append(d < dia || d == dia && !hay ? "&a■ " : d == dia ? "&6■ " : "&7■ ");
				}
				int luego = hay ? dia : dia + 1;
				this.getContainer().setItem(10, icono(
					Items.CHEST, "&eRegalo diario: día " + dia, s.toString().strip(),
					"&7" + (hay ? "Hoy: " : "Mañana: ") + String.join("&7, ", premios(Economia.regalo(this.jugador.getUUID(), luego, Economia.hoy() + luego - dia)))
				));
				return;
			}
			for (int i = 0; i < 7; i++) {
				int d = primero + i;
				boolean hecho = d < dia || d == dia && !hay;
				boolean hoy = d == dia && hay;
				long fecha = Economia.hoy() + d - dia;
				ItemStack caja = icono(
					hecho ? Items.STAINED_GLASS_PANE.pick(DyeColor.LIME) : hoy ? Items.CHEST : i == 6 ? Items.DIAMOND : Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY),
					(hecho ? "&a✔ Día " : hoy ? "&6&lHoy, día " : "&fDía ") + d + (Monumento.fiesta(fecha) ? " · regalo doble" : ""), premios(Economia.regalo(this.jugador.getUUID(), d, fecha))
				);
				this.getContainer().setItem(10 + i, this.dibujado ? con(caja, hecho ? "dia_hecho" : hoy ? "dia_hoy" : i == 6 ? "dia_gordo" : "dia_luego") : caja);
				if (hoy) {
					marcar(this.getContainer().getItem(10 + i), 10 + i);
					this.acciones.put(10 + i, x -> this.regalo());
				}
			}
		}

		private static String[] premios(Economia.Regalo r) {
			List<String> l = new ArrayList<>();
			l.add(Economia.resumen(r));
			r.objetos().forEach(i -> l.add("&f" + i.getCount() + " " + NOMBRES.getOrDefault(i.getItem(), "?")));
			return l.toArray(String[]::new);
		}
	}

	static void ivy(ServerPlayer j, String frase) {
		j.sendSystemMessage(Chat.vecino("ivy", frase));
	}

	/** Ivy no atiende por el móvil: hay que ir a verla. */
	static void deLejos(ServerPlayer j) {
		var texto = Chat.vecino("ivy", "Te atiendo en persona, en la plaza.");
		j.sendSystemMessage(Proteccion.ciudad(j) ? texto : texto.append(" ").append(Texto.boton("&e[Volver a la ciudad]", "/ciudad", "&7Espera cinco segundos sin moverte")));
	}

	private static String curar(ServerPlayer j) {
		int ahora = CalvosCraft.servidor().getTickCount();
		int falta = CURA.getOrDefault(j.getUUID(), 0) - ahora;
		if (falta > 0) {
			return "Disponible de nuevo en " + (falta / 1200 + 1) + " min.";
		}
		if (j.getHealth() >= j.getMaxHealth() && !j.getFoodData().needsFood()) {
			return "Tu salud ya está completa.";
		}
		CURA.put(j.getUUID(), ahora + ESPERA_CURA);
		j.setHealth(j.getMaxHealth());
		j.getFoodData().setFoodLevel(20);
		j.getFoodData().setSaturation(10);
		j.clearFire();
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
		return "Has recuperado toda la salud.";
	}
}
