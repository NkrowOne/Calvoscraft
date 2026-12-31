package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** El menú de la Calvomática. El dibujo sale de herramientas/generar_menu_calvomatica.py y las luces, de cliente/LucesMaquina.java. */
final class MenuCalvomatica extends Botonera {
	private static final Lamina LAMINA = new Lamina("menu_calvomatica.json", "calvomatica");
	/** Cada cuánto pasa un premio del escaparate, en ticks. */
	private static final int PASO = 11;
	private static final int ESCAPARATE = 14, TIRAR = 41, CINCO = 43;
	private static final int VARIAS = Calvomatica.PRECIO * Calvomatica.SEGUIDAS;

	private int pasos;
	private int siguiente;

	private MenuCalvomatica(int id, Inventory inventario, ServerPlayer j) {
		super(id, inventario, j);
		this.pasos = j.getRandom().nextInt(1000);
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuCalvomatica(id, inventario, j), dibujo(j)));
	}

	private static Parcelas.Cuenta cuenta(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID());
	}

	private static int faltan(ServerPlayer j) {
		Parcelas.Cuenta c = cuenta(j);
		return c.fichas > 0 ? 0 : Math.max(0, Calvomatica.PRECIO - c.monedas);
	}

	private static String seguro(ServerPlayer j) {
		int quedan = Calvomatica.SEGURO - cuenta(j).sinOro;
		return quedan <= 1 ? "¡Ultrarraro en la próxima!" : "Ultrarraro en " + quedan + " tiradas";
	}

	private static Component dibujo(ServerPlayer j) {
		Parcelas.Cuenta c = cuenta(j);
		if (!PaqueteRecursos.tiene(j)) {
			return Texto.de("&6&lCalvomática &8· &0" + Texto.numero(c.monedas) + " monedas");
		}
		int faltan = faltan(j);
		MutableComponent t = Component.empty().append(LAMINA.pieza(LAMINA.datos.get("fondo").getAsString()));
		if (c.fichas > 0) {
			t.append(LAMINA.pieza(LAMINA.datos.get("boleto").getAsString())).append(LAMINA.escribir("calvomatica_vales", 8, 161, c.fichas > 9 ? "9+" : String.valueOf(c.fichas), 0xE3CFFF));
		}
		t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("medidor").get(Math.min(20, c.sinOro * 20 / (Calvomatica.SEGURO - 1))).getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.get(c.fichas > 0 ? "gratis" : faltan > 0 ? "falta" : "tirar").getAsString()))
			.append(LAMINA.escribir("calvomatica_saldo", 10, 109, c.monedas > 999_999 ? c.monedas / 1_000_000 + " M" : Texto.numero(c.monedas), 0xFFD966))
			.append(LAMINA.centrar("calvomatica_seguro", 6, 133, seguro(j), 0xFFDE8A));
		if (faltan == 0) {
			t.append(LAMINA.pieza(LAMINA.datos.get(c.monedas >= VARIAS ? "cinco_encendido" : "cinco_apagado").getAsString()));
		} else {
			t.append(LAMINA.centrar("calvomatica_falta", 8, 133, "Te faltan " + faltan, 0xC9D5EE));
		}
		return t;
	}

	@Override
	protected Component titulo(String frase) {
		return dibujo(this.jugador);
	}

	@Override
	protected void decir(String frase) {
	}

	@Override
	protected int primero() {
		return TIRAR;
	}

	@Override
	protected void rellenar() {
		ServerPlayer j = this.jugador;
		Parcelas.Cuenta c = cuenta(j);
		int faltan = faltan(j);
		if (this.tactil || !this.dibujado) {
			this.getContainer().setItem(this.tactil ? 0 : 4, icono(
				Items.GOLD_INGOT, "&fTienes &e" + Texto.numero(c.monedas) + " monedas" + (c.fichas == 0 ? "" : "&f y &d" + c.fichas + (c.fichas == 1 ? " tirada gratis" : " tiradas gratis")), "&6" + seguro(j)
			));
		} else {
			this.nota(6, 3, icono(Items.GOLD_INGOT, "&e" + Texto.numero(c.monedas) + " monedas", c.fichas == 0 ? "&7Ivy te da más cada día" : "&d" + c.fichas + (c.fichas == 1 ? " tirada gratis" : " tiradas gratis")));
			this.nota(23, 4, icono(Items.CLOCK, "&6" + seguro(j), "&7La cuenta empieza de nuevo cada vez que consigues uno"));
		}
		if (!this.tactil) {
			for (int i = 0; i < 4; i++) {
				this.premio(i);
			}
		}
		ItemStack tirar = faltan > 0
			? icono(Items.GOLD_NUGGET, "&fTe faltan &e" + faltan + " monedas", "&7Ivy te da monedas cada día", "&7También puedes vender en el mercado")
			: con(icono(Items.PAPER, c.fichas > 0 ? "&d&lUsar una tirada gratis" : "&6&lTirar &fpor " + Calvomatica.PRECIO + " monedas"), c.fichas > 0 ? "premio_tirada" : "premio_monedas");
		boolean dos = this.dibujado && !this.tactil && faltan == 0;
		this.boton(TIRAR, dos ? 2 : this.dibujado ? 4 : 1, 1, faltan > 0 ? tirar : this.callado(tirar), x -> {
			if (faltan(j) > 0) {
				this.irse(MenuMonedas::abrir);
			} else {
				this.irse(Calvomatica::tirar);
			}
		}, 93, 87.4, dos ? 40 : 80, 18.6);
		if (c.monedas >= VARIAS) {
			this.boton(CINCO, dos ? 2 : 1, 1, this.callado(con(icono(Items.PAPER, "&c&lTirar " + Calvomatica.SEGUIDAS + " veces &fpor " + VARIAS + " monedas"), "premio_monedas")), x -> this.irse(q -> Calvomatica.tirar(q, true)), 135, 87.4, 38, 18.6);
		}
		this.boton(45, 3, 1, this.callado(icono(Items.CHEST, "&b&lPremios", "&7Todos los que pueden tocar")), x -> this.irse(VentanaCalvomatica::premios), 5, 111.6, 53, 12.6);
		this.boton(48, 3, 1, this.callado(icono(Items.BOOK, "&d&lMi colección", "&7Tus gorros, auras y demás premios")), x -> this.irse(MenuColeccion::abrir), 61.5, 111.6, 53, 12.6);
		this.boton(51, 3, 1, this.callado(icono(Items.KNOWLEDGE_BOOK, "&e&lCómo funciona", "&7Probabilidades y premios repetidos")), x -> this.irse(VentanaCalvomatica::ayuda), 118, 111.6, 53, 12.6);
	}

	/** El escaparate: un premio de cada rareza, que va cambiando. */
	private void premio(int i) {
		Premios.Rareza r = Premios.Rareza.values()[i];
		List<Premios.Premio> l = Premios.de(r);
		Premios.Premio p = l.get(this.pasos % l.size());
		ItemStack que = p.icono().get();
		que.setCount(1);
		que.set(DataComponents.ITEM_NAME, Texto.de(r.color + p.nombre()));
		que.set(DataComponents.LORE, new ItemLore(List.of(linea("&7" + r.nivel + " · " + r.peso + " %"))));
		this.getContainer().setItem(ESCAPARATE + i, que);
	}

	@Override
	public void broadcastChanges() {
		if (!this.tactil && this.jugador.containerMenu == this && this.jugador.tickCount % PASO == 0) {
			// Uno cada vez, de izquierda a derecha, como los rodillos de una máquina.
			this.premio(this.siguiente);
			this.siguiente = (this.siguiente + 1) % 4;
			if (this.siguiente == 0) {
				this.pasos++;
			}
		}
		super.broadcastChanges();
	}
}
