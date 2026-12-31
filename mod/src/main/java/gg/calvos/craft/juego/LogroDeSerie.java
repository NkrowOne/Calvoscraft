package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

/**
 * Un aviso con la forma de un logro de Minecraft, arriba a la derecha, para quien juega sin el modpack o en Bedrock (Geyser lo convierte en su aviso de arriba).
 * Con el modpack se usa la placa dorada de {@link Peticiones#avisar}.
 * El juego solo enseña ese aviso al conseguir un progreso: se le manda uno inventado, ya conseguido, y se retira en el mismo momento para que no aparezca en la pantalla de progresos.
 */
final class LogroDeSerie {
	private static final String PASO = "hecho";
	private static int cuenta;

	private LogroDeSerie() {
	}

	/** @param titulo en una línea corta: caben unas 20 letras */
	static void mostrar(ServerPlayer j, ItemStack dibujo, String titulo) {
		Identifier id = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "aviso/" + cuenta++);
		DisplayInfo ficha = new DisplayInfo(ItemStackTemplate.fromNonEmptyStack(dibujo), Component.literal(titulo), Component.empty(), Optional.empty(), AdvancementType.GOAL, true, false, true);
		AdvancementRequirements pide = AdvancementRequirements.allOf(List.of(PASO));
		Advancement logro = new Advancement(Optional.empty(), Optional.of(ficha), AdvancementRewards.EMPTY, Map.of(), pide, false);
		AdvancementProgress hecho = new AdvancementProgress();
		hecho.update(pide);
		hecho.grantProgress(PASO);
		j.connection.send(new ClientboundUpdateAdvancementsPacket(false, List.of(new ClientboundUpdateAdvancementsPacket.PositionedAdvancement(new AdvancementHolder(id, logro), 0, 0)), Set.of(), Map.of(id, hecho), true));
		j.connection.send(new ClientboundUpdateAdvancementsPacket(false, List.of(), Set.of(id), Map.of(), false));
	}
}
