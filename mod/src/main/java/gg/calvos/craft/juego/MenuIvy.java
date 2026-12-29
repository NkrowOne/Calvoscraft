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
		Items.BREAD, "pan", Items.IRON_INGOT, "hierro", Items.EXPERIENCE_BOTTLE, "frascos de experiencia", Items.GOLD_INGOT, "oro", Items.GOLDEN_CARROT, "zanahorias doradas",
		Items.DIAMOND, "diamantes", Items.NETHERITE_SCRAP, "restos de netherita"
	);

	private MenuIvy() {
	}

	public static void abrir(ServerPlayer j) {
		j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> new Botones(id, inventario, j), titulo(j, saludo(j))));
	}

	private static String saludo(ServerPlayer j) {
		UUID id = j.getUUID();
		if (Economia.pendiente(id)) {
			return "Tu regalo de hoy está listo.";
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

	private static final class Botones extends Botonera {
		Botones(int id, Inventory inventario, ServerPlayer j) {
			super(id, inventario, j);
			this.colocar();
		}

		@Override
		protected Component titulo(String frase) {
			return MenuIvy.titulo(this.jugador, frase);
		}

		@Override
		protected void decir(String frase) {
			ivy(this.jugador, frase);
		}

		private void hacer(Function<ServerPlayer, String> accion) {
			this.contestar(accion.apply(this.jugador));
		}

		@Override
		protected void rellenar() {
			ServerPlayer j = this.jugador;
			UUID quien = j.getUUID();
			this.semana();
			boolean pendiente = Economia.pendiente(quien);
			if (pendiente) {
				this.boton(19, 7, 1, icono(Items.CHEST, "&6&lRecoger el regalo de hoy"), x -> this.hacer(Economia::recoger));
			}
			Encargos.Encargo e = Encargos.hoy();
			boolean cobrado = Encargos.cobrado(quien);
			this.boton(
				27, 3, 2,
				icono(
					Items.WRITABLE_BOOK, "&6&lEncargo del día", "&f" + e.que(), "&7Recompensa: &e" + Encargos.PAGA + " monedas",
					cobrado ? "&aCompletado" : "&7Progreso: &f" + Encargos.llevo(j) + "&7 de &f" + e.cuanto() + e.unidad()
				),
				x -> this.hacer(Encargos::cobrar)
			);
			Plano.Tamano falta = Parcelas.siguiente(quien);
			this.boton(
				30, 3, 2,
				icono(
					Items.GRASS_BLOCK, "&a&lTus parcelas",
					falta == null ? "&7Ya tienes las tres parcelas" : falta.precio == 0 ? "&7La primera es gratis" : "&7Siguiente: &f" + falta.nombre + "&7, &e" + falta.precio + " monedas"
				),
				x -> this.irse(Ventanas::parcelas)
			);
			this.boton(33, 3, 2, icono(Items.GOLDEN_APPLE, "&c&lCúrame", "&7Recupera vida y hambre", "&7Cada 5 minutos"), x -> this.hacer(MenuIvy::curar));
			this.boton(45, 3, 1, icono(Items.ENDER_PEARL, "&b&lMundo salvaje", "&7Un lugar aleatorio para explorar", "&cHay PvP"), x -> this.irse(Salvaje::viajar));
			this.boton(48, 3, 1, icono(Items.IRON_SWORD, "&6&lClasificación", "&7Clasificación de combates entre jugadores"), x -> this.irse(Ventanas::calvas));
			this.boton(51, 3, 1, icono(Items.BOOK, "&d&lAyuda", "&7Guía de opciones del servidor"), x -> this.irse(Ventanas::ayuda));
		}

		/** La semana de regalos: lo cobrado, el de hoy y lo que viene. */
		private void semana() {
			UUID quien = this.jugador.getUUID();
			boolean hay = Economia.pendiente(quien);
			int dia = Economia.diaDeRacha(quien);
			int primero = dia - (dia - 1) % 7;
			for (int i = 0; i < 7; i++) {
				int d = primero + i;
				boolean hecho = d < dia || d == dia && !hay;
				boolean hoy = d == dia && hay;
				ItemStack caja = icono(
					hecho ? Items.STAINED_GLASS_PANE.pick(DyeColor.LIME) : hoy ? Items.CHEST : i == 6 ? Items.DIAMOND : Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY),
					(hecho ? "&a✔ Día " : hoy ? "&6&lHoy, día " : "&fDía ") + d, premios(Economia.regalo(d))
				);
				this.getContainer().setItem(10 + i, this.dibujado ? con(caja, hecho ? "dia_hecho" : hoy ? "dia_hoy" : i == 6 ? "dia_gordo" : "dia_luego") : caja);
				if (hoy) {
					this.acciones.put(10 + i, x -> this.hacer(Economia::recoger));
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
		j.sendSystemMessage(Texto.de("&d&lIvy &7» &f" + frase));
	}

	/** Ivy no atiende por el móvil: hay que ir a verla. */
	static void deLejos(ServerPlayer j) {
		var texto = Texto.de("&d&lIvy &7» &fTe atiendo en persona, en la plaza.");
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
