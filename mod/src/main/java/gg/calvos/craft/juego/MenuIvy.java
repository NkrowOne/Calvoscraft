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
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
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
	private static final Map<Item, String> NOMBRES = Map.of(
		Items.BREAD, "panes", Items.IRON_INGOT, "lingotes de hierro", Items.EXPERIENCE_BOTTLE, "frascos de experiencia", Items.GOLD_INGOT, "lingotes de oro", Items.GOLDEN_CARROT, "zanahorias doradas",
		Items.DIAMOND, "diamantes", Items.NETHERITE_SCRAP, "restos de netherita"
	);

	private MenuIvy() {
	}

	public static void abrir(ServerPlayer j) {
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Botones(id, inventario, j), titulo(j, saludo(j))), saludo(j));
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
			return Texto.de("&5&lIvy &8· &0" + monedas + " monedas");
		}
		Encargos.Encargo e = Encargos.hoy();
		int llevo = Encargos.cobrado(id) ? e.cuanto() : Encargos.llevo(j);
		String cuenta = Encargos.cobrado(id) ? "Hecho" : llevo >= e.cuanto() ? "Listo" : llevo + "/" + e.cuanto();
		return Component.empty()
			.append(LAMINA.pieza(LAMINA.datos.get("fondo").getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.get(Economia.pendiente(id) ? "recoger" : "vuelve").getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("progreso").get(llevo * 10 / e.cuanto()).getAsString()))
			.append(LAMINA.escribir("monedas", 8, 134 + (36 - LAMINA.ancho(monedas, 8)) / 2, monedas, 0xFFFFFF))
			.append(LAMINA.escribir("frase", 8, 45, frase, 0xDDD3FF))
			.append(LAMINA.escribir("cuenta", 6.4, 40 - LAMINA.ancho(cuenta, 6.4) / 2, cuenta, llevo >= e.cuanto() ? 0x7FE09A : 0xA5B4D4));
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
			return Texto.de("&5&l" + r.motivo().split(" ")[0] + " &8· &0+" + r.regalo().monedas() + " monedas");
		}
		List<Pieza> piezas = piezas(r.regalo());
		MutableComponent t = Component.empty()
			.append(LAMINA.pieza(LAMINA.datos.get("fondo").getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.get("recibo").getAsString()));
		LAMINA.datos.getAsJsonArray("premios").get(piezas.size() - 1).getAsJsonArray().forEach(x -> t.append(LAMINA.pieza(x.getAsString())));
		t.append(LAMINA.centrar("monedas", 8, 152, String.valueOf(saldo), 0xFFFFFF))
			.append(LAMINA.escribir("frase", 8, 45, r.frase(), 0xDDD3FF))
			.append(LAMINA.centrar("recibo_titulo", 8, 88, r.titulo(), r.extra() ? 0xFFD66E : 0xFFFFFF))
			.append(LAMINA.escribir("recibo_pie", 6.4, 18, r.pie(), 0xFFFFFF))
			.append(LAMINA.escribir("recibo_pie", 6.4, 103, "Tienes " + saldo + " monedas", 0xFFFFFF));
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

	/** Queda escrito en el chat, por si se cierra el menú sin leerlo. */
	private static void apuntar(ServerPlayer j, Economia.Recibo r) {
		List<String> l = piezas(r.regalo()).stream().map(p -> "&e" + p.cuanto + " " + p.que).toList();
		String todo = l.size() == 1 ? l.getFirst() : String.join("&f, ", l.subList(0, l.size() - 1)) + " &fy " + l.getLast();
		ivy(j, r.motivo() + ": " + todo + "&f. " + r.donde() + "Ahora tienes &e" + Parcelas.cuenta(j.getUUID()).monedas + " monedas&f.");
	}

	private static final class Botones extends Botonera {
		/** Lo que se acaba de cobrar, mientras se enseña. */
		private Economia.Recibo recibo;

		Botones(int id, Inventory inventario, ServerPlayer j) {
			super(id, inventario, j);
			this.colocar();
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
				this.getContainer().setItem(22 + 2 * i - piezas.size() + 1, icono);
			}
			if (!this.dibujado) {
				this.getContainer().setItem(4, icono(Items.CHEST, (this.recibo.extra() ? "&6&l" : "&f&l") + this.recibo.titulo()));
				this.getContainer().setItem(39, icono(Items.CLOCK, "&a" + this.recibo.pie()));
				this.getContainer().setItem(41, icono(Items.GOLD_BLOCK, "&fTienes &e" + Parcelas.cuenta(this.jugador.getUUID()).monedas + " monedas"));
			}
			this.boton(46, 7, 1, icono(Items.DYE.pick(DyeColor.LIME), "&a&lContinuar"), x -> this.irse(MenuIvy::abrir), 26, 109, 126, 14);
		}

		private void hacer(Function<ServerPlayer, String> accion) {
			this.contestar(accion.apply(this.jugador));
		}

		@Override
		protected String imagen(int hueco) {
			String cual = this.recibo != null ? null : Map.of(19, "regalo", 27, "recado", 30, "parcelas", 33, "curacion").get(hueco);
			return cual == null ? null : "ui/calvos/icono_" + cual;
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
				this.boton(19, 7, 1, icono(Items.CHEST, "&6&lRecoger el regalo de hoy"), x -> this.regalo(), 26, 55, 126, 14);
			}
			Encargos.Encargo e = Encargos.hoy();
			boolean cobrado = Encargos.cobrado(quien);
			this.boton(
				27, 3, 2,
				icono(
					Items.WRITABLE_BOOK, "&6&lEncargo del día", "&f" + e.que() + (this.tactil ? cobrado ? " &a✔" : " &e(" + Encargos.llevo(j) + "/" + e.cuanto() + ")" : ""), "&7Recompensa: &e" + Encargos.PAGA + " monedas",
					cobrado ? "&aCompletado" : "&7Progreso: &f" + Encargos.llevo(j) + "&7 de &f" + e.cuanto() + e.unidad()
				),
				x -> this.cobrar(Encargos.cobrar(j), Encargos.estado(j)), 5, 77, 53, 31
			);
			Plano.Tamano falta = Parcelas.siguiente(quien);
			this.boton(
				30, 3, 2,
				icono(
					Items.GRASS_BLOCK, "&a&lMis parcelas",
					falta == null ? "&7Ya tienes las tres parcelas" : falta.precio == 0 ? "&7La primera es gratis" : "&7Siguiente: &f" + falta.nombre + "&7, &e" + falta.precio + " monedas"
				),
				x -> this.irse(Ventanas::parcelas), 61.5, 77, 53, 31
			);
			this.boton(33, 3, 2, icono(Items.GOLDEN_APPLE, "&c&lCúrame", "&7Recupera vida y hambre", "&7Cada 5 minutos"), x -> this.hacer(MenuIvy::curar), 118, 77, 53, 31);
			for (int i = 0; i < 3; i++) {
				this.icono(36 + 3 * i, new ItemStack(i == 0 ? Items.WRITABLE_BOOK : i == 1 ? Items.GRASS_BLOCK : Items.GOLDEN_APPLE));
			}
			this.boton(45, 3, 1, icono(Items.ENDER_PEARL, "&b&lMundo salvaje", "&7Un lugar aleatorio para explorar", "&cHay PvP"), x -> this.irse(Salvaje::viajar), 5, 111, 53, 13);
			this.boton(48, 3, 1, icono(Items.IRON_SWORD, "&6&lClasificación", "&7Clasificación de combates entre jugadores"), x -> this.irse(Ventanas::calvas), 61.5, 111, 53, 13);
			this.boton(51, 3, 1, icono(Items.BOOK, "&d&lAyuda", "&7Guía de opciones del servidor"), x -> this.irse(Ventanas::ayuda), 118, 111, 53, 13);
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
					"&7" + (hay ? "Hoy: " : "Mañana: ") + String.join("&7, ", premios(Economia.regalo(luego, Economia.hoy() + luego - dia)))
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
					(hecho ? "&a✔ Día " : hoy ? "&6&lHoy, día " : "&fDía ") + d + (Monumento.fiesta(fecha) ? " · regalo doble" : ""), premios(Economia.regalo(d, fecha))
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
			r.objetos().forEach(i -> l.add("&f" + i.getCount() + " × " + NOMBRES.getOrDefault(i.getItem(), "?")));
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
