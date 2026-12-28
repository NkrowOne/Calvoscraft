package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Plano;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.Level;

/** Cartel de cada parcela con su número y su dueño. */
public final class Carteles {
	private Carteles() {
	}

	/** @param dueno nombre del dueño, o null si está libre */
	public static void escribir(LevelAccessor nivel, Plano.Parcela p, String dueno) {
		if (!(nivel.getBlockEntity(p.cartel()) instanceof SignBlockEntity cartel)) {
			return;
		}
		Component[] lineas = dueno == null
			? new Component[] {Texto.de("&6&lParcela " + p.id()), Texto.de("&a&lLIBRE"), Texto.de("&f" + p.tamano().nombre + " " + p.lado() + "×" + p.lado()),
				Texto.de(p.tamano().precio == 0 ? "&eGratis" : "&e" + p.tamano().precio + " monedas")}
			: new Component[] {Texto.de("&6&lParcela " + p.id()), Texto.de("&f&l" + dueno), Texto.de("&7" + p.tamano().nombre), Component.empty()};
		SignText.Mutable t = SignText.EMPTY.asMutable();
		for (int i = 0; i < 4; i++) {
			t.setLine(i, lineas[i]);
		}
		t.setTextGlowing(true);
		cartel.setText(t.asImmutable(), SignTextSlot.FRONT);
		cartel.setText(t.asImmutable(), SignTextSlot.BACK);
		cartel.setWaxed(true);
		cartel.setChanged();
		if (nivel instanceof Level l) {
			l.sendBlockUpdated(p.cartel(), cartel.getBlockState(), cartel.getBlockState(), Block.UPDATE_CLIENTS);
		}
	}
}
