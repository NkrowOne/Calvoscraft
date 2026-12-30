package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.abrir;
import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.cifras;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import gg.calvos.craft.juego.Ventanas.Cifra;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;

/** El menú de las bases protegidas: /base, o un clic en el atril o en una torreta. */
final class MenuBase {
	private static final int ANCHO = 220;

	private MenuBase() {
	}

	static void registrar(CommandDispatcher<CommandSourceStack> d) {
		d.register(
			literal("base")
				.executes(c -> Comandos.con(c, (j, x) -> aqui(j)))
				.then(literal("todas").executes(c -> Comandos.con(c, (j, x) -> todas(j))))
				.then(literal("proteger").executes(c -> Comandos.con(c, (j, x) -> PiezaBase.elegir(j, PiezaBase.Cual.ATRIL))))
				.then(literal("torreta").executes(c -> Comandos.con(c, (j, x) -> PiezaBase.elegir(j, PiezaBase.Cual.TORRETA))).then(numero().then(torreta().executes(c -> Comandos.con(c, (j, x) -> {
					Bases.Base b = cual(j, x);
					Bases.Torreta t = cual(b, x);
					if (t != null) {
						torreta(j, b, t);
					}
				})))))
				.then(literal("ver").then(numero().executes(c -> Comandos.con(c, (j, x) -> {
					Bases.Base b = cual(j, x);
					if (b != null) {
						base(j, b);
					}
				}))))
				.then(literal("borde").then(numero().executes(c -> Comandos.con(c, (j, x) -> {
					Bases.Base b = cual(j, x);
					if (b != null) {
						PiezaBase.verBorde(j, b);
						j.sendSystemMessage(Texto.de("&fTu base llega hasta la &blínea azul"), true);
					}
				}))))
				.then(literal("flechas").executes(c -> Comandos.con(c, (j, x) -> todasLasFlechas(j))))
				.then(literal("torretas").then(numero().executes(c -> Comandos.con(c, (j, x) -> {
					Bases.Base b = cual(j, x);
					if (b != null) {
						torretas(j, b);
					}
				}))))
				.then(literal("modo").then(numero().then(torreta().executes(c -> Comandos.con(c, (j, x) -> {
					Bases.Base b = cual(j, x);
					Bases.Torreta t = cual(b, x);
					if (t != null) {
						Bases.cambiarModo(t);
						torreta(j, b, t);
					}
				})))))
				.then(literal("guardar").then(numero().then(torreta().executes(c -> Comandos.con(c, (j, x) -> {
					Bases.Base b = cual(j, x);
					Bases.Torreta t = cual(b, x);
					if (t != null && !Pirateo.ocupada(j, b)) {
						Bases.retirar(j.level().getServer().overworld(), b, t);
						j.sendSystemMessage(Texto.aviso("&aTorreta guardada. &fPuedes volver a colocarla gratis desde &e/base"));
					}
				})))))
				.then(literal("mover").then(numero().then(torreta().executes(c -> Comandos.con(c, (j, x) -> {
					Bases.Base b = cual(j, x);
					Bases.Torreta t = cual(b, x);
					if (t != null && !Pirateo.ocupada(j, b)) {
						Bases.retirar(j.level().getServer().overworld(), b, t);
						PiezaBase.elegir(j, PiezaBase.Cual.TORRETA);
					}
				})))))
				.then(literal("retirar").then(numero()
					.executes(c -> Comandos.con(c, (j, x) -> {
						Bases.Base b = cual(j, x);
						if (b != null) {
							seguro(j, b);
						}
					}))
					.then(literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> {
						Bases.Base b = cual(j, x);
						if (b != null && !Pirateo.ocupada(j, b)) {
							Bases.retirar(j.level().getServer().overworld(), b);
							j.sendSystemMessage(Texto.aviso("&aCentinela retirado. &fEste sitio ya no está protegido. Puedes volver a colocarlo gratis desde &e/base"));
						}
					})))))
				.then(literal("piratear").executes(c -> Comandos.con(c, (j, x) -> Pirateo.empezar(j))))
				.then(literal("repetir").executes(c -> Comandos.con(c, (j, x) -> Pirateo.listo(j))))
				.then(literal("color").then(argument("cual", IntegerArgumentType.integer(1, 4)).executes(c -> Comandos.con(c, (j, x) -> Pirateo.pulsar(j, IntegerArgumentType.getInteger(x, "cual"))))))
				.then(literal("anular").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> Comandos.con(c, (j, x) -> anular(j))))
		);
	}

	private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> numero() {
		return argument("base", IntegerArgumentType.integer(1, Bases.SITIOS));
	}

	private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> torreta() {
		return argument("torreta", IntegerArgumentType.integer(1, Bases.TORRETAS));
	}

	private static Bases.Base cual(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		int n = IntegerArgumentType.getInteger(c, "base");
		List<Bases.Base> suyas = Bases.de(j.getUUID()).bases;
		if (n > suyas.size()) {
			j.sendSystemMessage(Texto.aviso("&cEsa base no existe. Consulta las tuyas con &e/base"));
			return null;
		}
		return suyas.get(n - 1);
	}

	private static Bases.Torreta cual(Bases.Base b, CommandContext<CommandSourceStack> c) {
		int n = IntegerArgumentType.getInteger(c, "torreta");
		return b == null || n > b.torretas.size() ? null : b.torretas.get(n - 1);
	}

	private static int numero(Bases.Base b) {
		return Bases.de(b.dueno).bases.indexOf(b) + 1;
	}

	/** Si está en su base, la de aquí; si no, todas. */
	private static void aqui(ServerPlayer j) {
		Bases.Base b = Bases.en(j);
		if (b != null && b.dueno.equals(j.getUUID())) {
			base(j, b);
		} else if (b != null && !Bases.permite(b, j)) {
			Pirateo.menu(j, b);
		} else {
			todas(j);
		}
	}

	private static String coste(int guardados, int precio) {
		return guardados > 0 ? "&7Gratis: " + (guardados == 1 ? "tienes 1 sin colocar" : "tienes " + guardados + " sin colocar") : precio == 0 ? "&aEl primero es gratis" : "&e" + Texto.numero(precio) + " monedas";
	}

	static void todas(ServerPlayer j) {
		Bases.Dueno d = Bases.de(j.getUUID());
		List<ActionButton> botones = new ArrayList<>();
		if (d.bases.size() < Bases.SITIOS) {
			botones.add(principal(boton("shield", "&a&lProteger este sitio", coste(d.atrilesGuardados(), Bases.precio(j.getUUID(), PiezaBase.Cual.ATRIL)), ANCHO, orden("/base proteger"))));
		}
		for (Bases.Base b : d.bases) {
			botones.add(boton("filled_map", "&fBase " + numero(b) + " &7· &e" + b.x + ", " + b.z, "&7Torretas, flechas y protección", ANCHO, orden("/base ver " + numero(b))));
		}
		String explica = d.bases.isEmpty()
			? "&fColoca un Centinela en el mundo salvaje. Protege 48 × 48 bloques a su alrededor, de arriba abajo: solo tú y tus amigos podréis construir, romper y abrir cofres." + (d.atriles == 0 ? "\n&aEl primero es gratis. &7Los siguientes cuestan " + Texto.numero(Bases.PRECIO) + " monedas" : "")
			: "&fElige una base para ver sus torretas y sus flechas.";
		abrir(
			j, "&lMi base", true, DialogAction.CLOSE,
			List.of(cifras(new Cifra("Bases protegidas", d.bases.size() + " de " + Bases.SITIOS), new Cifra("Monedas", Texto.numero(Parcelas.cuenta(j.getUUID()).monedas))), texto(explica)),
			List.of(), botones, boton("Cerrar", null, 100, null), 1
		);
	}

	static void base(ServerPlayer j, Bases.Base b) {
		int n = numero(b);
		Bases.Dueno d = Bases.de(b.dueno);
		boolean aqui = Bases.en(j) == b;
		List<ActionButton> botones = new ArrayList<>();
		if (aqui && b.torretas.size() < Bases.TORRETAS) {
			botones.add(principal(boton("calvoscraft:base/icono_torreta", "&a&lColocar una torreta", coste(d.torretasGuardadas(), Bases.PRECIO_TORRETA), ANCHO, orden("/base torreta"))));
		}
		if (!b.torretas.isEmpty()) {
			botones.add(boton("calvoscraft:base/icono_torreta", "&fMis torretas", "&7Elige a quién disparan, cárgalas o cámbialas de sitio", ANCHO, orden("/base torretas " + n)));
		}
		if (aqui) {
			botones.add(boton("light_blue_dye", "&bVer hasta dónde llega", "&7Muestra el borde durante unos segundos", ANCHO, orden("/base borde " + n)));
		}
		botones.add(boton("writable_book", "&bAmigos", "&7Elige quién puede construir y abrir cofres contigo", ANCHO, orden("/amigos")));
		botones.add(boton("barrier", "&cRetirar el Centinela", "&7El sitio deja de estar protegido", ANCHO, orden("/base retirar " + n)));
		String nota = d.flechas == 0 && !b.torretas.isEmpty() ? "&cTus torretas no tienen flechas."
			: b.torretas.isEmpty() ? "&fUna torreta dispara a los monstruos y a los intrusos que entran en tu base. Nunca a ti ni a tus amigos."
			: "&fHaz clic en una torreta para cambiar a quién dispara.";
		abrir(
			j, "&lBase " + n, true, DialogAction.CLOSE,
			List.of(cifras(new Cifra("Torretas", b.torretas.size() + " de " + Bases.TORRETAS), new Cifra("Flechas", Texto.numero(d.flechas)), new Cifra("Monedas", Texto.numero(Parcelas.cuenta(j.getUUID()).monedas))), texto(nota)),
			List.of(), botones, boton("Volver", null, 100, orden("/base todas")), 1
		);
	}

	private static void torretas(ServerPlayer j, Bases.Base b) {
		int n = numero(b);
		List<ActionButton> botones = new ArrayList<>();
		botones.add(principal(boton("arrow", "&a&lCargar flechas", "&7Guarda las flechas que llevas para tus torretas", ANCHO, orden("/base flechas"))));
		for (int i = 0; i < b.torretas.size(); i++) {
			Bases.Torreta t = b.torretas.get(i);
			botones.add(boton("calvoscraft:base/icono_torreta", "&fTorreta " + (i + 1) + " &7· &e" + t.x + ", " + t.z, "&f" + t.modo.dice(), ANCHO, orden("/base torreta " + n + " " + (i + 1))));
		}
		abrir(
			j, "&lMis torretas", true, DialogAction.CLOSE,
			List.of(cifras(new Cifra("Torretas", b.torretas.size() + " de " + Bases.TORRETAS), new Cifra("Flechas", Texto.numero(Bases.de(b.dueno).flechas))), texto("&fHaz clic en una torreta para cambiar a quién dispara.\n&7Los intrusos son los jugadores que no están en tu lista de amigos.")),
			List.of(), botones, boton("Volver", null, 100, orden("/base ver " + n)), 1
		);
	}

	static void torreta(ServerPlayer j, Bases.Base b, Bases.Torreta t) {
		String cual = numero(b) + " " + (b.torretas.indexOf(t) + 1);
		abrir(
			j, "&lTorreta " + (b.torretas.indexOf(t) + 1), true, DialogAction.CLOSE,
			List.of(cifras(new Cifra("Flechas", Texto.numero(Bases.de(b.dueno).flechas))), texto("&fTambién puedes hacer clic en la torreta para cambiar a quién dispara, y cargarla haciendo clic con flechas en la mano.")),
			List.of(),
			List.of(
				principal(boton("target", "&f" + t.modo.dice(), "&7Haz clic para cambiar a quién dispara", ANCHO, orden("/base modo " + cual))),
				boton("compass", "&fMover", "&7Elige otro sitio dentro de tu base", ANCHO, orden("/base mover " + cual)),
				boton("chest", "&fGuardar", "&7Podrás volver a colocarla gratis", ANCHO, orden("/base guardar " + cual))
			),
			boton("Volver", null, 100, orden("/base torretas " + numero(b))), 1
		);
	}

	private static void seguro(ServerPlayer j, Bases.Base b) {
		int n = numero(b);
		abrir(
			j, "&l¿Retirar el Centinela?", true, DialogAction.CLOSE,
			List.of(texto("&fCualquier jugador podrá construir, romper y abrir los cofres de la base " + n + ".\n&7El Centinela y las torretas quedan guardados y podrás colocarlos gratis en otro sitio.")),
			List.of(), List.of(boton("barrier", "&cRetirar el Centinela", null, ANCHO, orden("/base retirar " + n + " confirmar"))), boton("Volver", null, 100, orden("/base ver " + n)), 1
		);
	}

	/** Las que lleva en la mano. */
	static void cargar(ServerPlayer j, Bases.Base b, ItemStack flechas) {
		int caben = Bases.cargarFlechas(b, flechas.getCount());
		flechas.shrink(caben);
		decir(j, b, caben);
	}

	private static void todasLasFlechas(ServerPlayer j) {
		List<Bases.Base> suyas = Bases.de(j.getUUID()).bases;
		Bases.Base aqui = Bases.en(j), b = aqui != null && Bases.permite(aqui, j) ? aqui : suyas.isEmpty() ? null : suyas.getFirst();
		if (b == null) {
			todas(j);
			return;
		}
		if (Obra.activa(j) || Juegos.juega(j)) {
			j.sendSystemMessage(Texto.aviso("&cAhora no puedes cargar flechas. Hazlo en el mundo salvaje"));
			return;
		}
		int total = 0, lleva = 0;
		for (int i = 0; i < j.getInventory().getContainerSize(); i++) {
			ItemStack f = j.getInventory().getItem(i);
			if (f.is(ItemTags.ARROWS)) {
				lleva += f.getCount();
				int caben = Bases.cargarFlechas(b, f.getCount());
				f.shrink(caben);
				total += caben;
			}
		}
		if (lleva == 0) {
			j.sendSystemMessage(Texto.aviso("&cNo llevas flechas en el inventario"));
		} else {
			decir(j, b, total);
		}
	}

	private static void decir(ServerPlayer j, Bases.Base b, int cargadas) {
		int hay = Bases.de(b.dueno).flechas;
		j.sendSystemMessage(Texto.aviso(
			cargadas == 0 ? "&cNo caben más flechas. &fHay &e" + Texto.numero(hay)
				: "&a" + (cargadas == 1 ? "Has cargado 1 flecha" : "Has cargado " + Texto.numero(cargadas) + " flechas") + ". &fAhora hay &e" + Texto.numero(hay)
		));
	}

	private static void anular(ServerPlayer j) {
		Bases.Base b = Bases.en(j);
		if (b == null) {
			j.sendSystemMessage(Texto.aviso("&cAquí no hay ninguna base protegida"));
			return;
		}
		String de = Parcelas.nombre(b.dueno), donde = b.x + ", " + b.z;
		Bases.retirar(j.level(), b);
		Parcelas.cambiar(b.dueno, c -> c.avisos.add("&fUn administrador ha retirado la protección de tu base de &e" + donde + "&f. El Centinela y las torretas están guardados en &e/base"));
		j.sendSystemMessage(Texto.aviso("&aProtección retirada. &fEra de &6" + de));
	}
}
