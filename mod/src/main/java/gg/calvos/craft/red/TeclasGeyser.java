package gg.calvos.craft.red;

import gg.calvos.craft.juego.Teclas;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.geysermc.floodgate.util.UiProfile;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.bedrock.camera.GuiElement;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.InputMode;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.inventory.ContainerId;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.MobEquipmentPacket;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.PlayerHotbarPacket;
import org.geysermc.geyser.translator.protocol.PacketTranslator;

/**
 * Las teclas de {@link Teclas} en la pantalla de Bedrock. Cada una es un hueco de la barra de objetos: al tocarla, el juego elige ese hueco y lo cuenta. Aquí no se cambia de objeto: se da la nota y
 * se vuelve a dejar elegido el último, para que la misma tecla sirva otra vez. Mientras tanto, los nueve huecos enseñan el instrumento, que es lo que se ve en la mano. Solo cambia lo que ve:
 * ni Geyser ni el servidor mueven nada, y al acabar se le vuelve a enseñar lo que lleva.
 */
record TeclasGeyser(GeyserApi geyser) implements Teclas.Tablero {
	/** El hueco que se queda elegido entre dos toques. No es ninguna tecla. */
	private static final int NINGUNA = 8;
	/** Lo que hay en su sitio. Con la interfaz clásica, también la vida y lo demás que va encima de la barra de objetos; con la de móvil está arriba. */
	private static final GuiElement[] SOBRAN = {GuiElement.HOTBAR, GuiElement.PROGRESS_BAR, GuiElement.ITEM_TEXT_POPUP, GuiElement.TOOL_TIPS},
		DEBAJO = {GuiElement.HEALTH, GuiElement.FOOD_BAR, GuiElement.ARMOR, GuiElement.AIR_BUBBLES_BAR, GuiElement.VEHICLE_HEALTH};
	/** Quienes las tienen puestas. */
	private static final Set<UUID> TOCAN = ConcurrentHashMap.newKeySet();

	@SuppressWarnings("unchecked")
	static void preparar(GeyserApi geyser) {
		Teclas.tablero = new TeclasGeyser(geyser);
		PacketTranslator<MobEquipmentPacket> elige = (PacketTranslator<MobEquipmentPacket>) Registries.BEDROCK_PACKET_TRANSLATORS.get(MobEquipmentPacket.class);
		if (!(elige instanceof Elige)) {
			Registries.BEDROCK_PACKET_TRANSLATORS.register(MobEquipmentPacket.class, new Elige(elige));
			Registries.BEDROCK_PACKET_TRANSLATORS.register(InventoryTransactionPacket.class, new Usa((PacketTranslator<InventoryTransactionPacket>) Registries.BEDROCK_PACKET_TRANSLATORS.get(InventoryTransactionPacket.class)));
		}
	}

	static boolean puestas(GeyserSession s) {
		return TOCAN.contains(s.javaUuid());
	}

	private void con(UUID jugador, Consumer<GeyserSession> hace) {
		if (this.geyser.connectionByUuid(jugador) instanceof GeyserSession s) {
			s.ensureInEventLoop(() -> hace.accept(s));
		}
	}

	@Override
	public boolean tactil(UUID jugador) {
		return this.geyser.connectionByUuid(jugador) instanceof GeyserSession s && s.getInputCache().getInputMode() == InputMode.TOUCH;
	}

	@Override
	public void pon(UUID jugador) {
		TOCAN.add(jugador);
		this.con(jugador, s -> {
			if (puestas(s)) {
				s.camera().hideElement(SOBRAN);
				if (s.getClientData().getUiProfile() == UiProfile.CLASSIC) {
					s.camera().hideElement(DEBAJO);
				}
				disfraza(s);
			}
		});
	}

	@Override
	public void escribe(UUID jugador, String texto) {
		this.con(jugador, s -> AvisosGeyser.escribe(s, texto));
	}

	@Override
	public void quita(UUID jugador) {
		TOCAN.remove(jugador);
		this.con(jugador, s -> {
			s.camera().resetElement(SOBRAN);
			s.camera().resetElement(DEBAJO);
			s.getPlayerInventoryHolder().updateInventory();
			elige(s, s.getPlayerInventory().getHeldItemSlot());
		});
	}

	/** Lo que lleva en la mano, en los nueve huecos. */
	private static void disfraza(GeyserSession s) {
		ItemData lleva = sinBoton(s, s.getPlayerInventory().getItemInHand().getItemData(s));
		for (int i = 0; i <= NINGUNA; i++) {
			InventorySlotPacket p = new InventorySlotPacket();
			p.setContainerId(ContainerId.INVENTORY);
			p.setSlot(i);
			p.setItem(lleva);
			s.sendUpstreamPacket(p);
		}
		elige(s, NINGUNA);
	}

	/** El mismo instrumento, pero sin el botón «Tocar» de {@link BotonTactil}, que quedaría encima de las teclas. Si no tiene doble, el suyo. */
	private static ItemData sinBoton(GeyserSession s, ItemData lleva) {
		if (lleva.getDefinition() == null) {
			return lleva;
		}
		ItemDefinition doble = s.getItemMappings().getDefinition(lleva.getDefinition().getIdentifier() + "_suena");
		return doble == null ? lleva : lleva.toBuilder().definition(doble).build();
	}

	private static void elige(GeyserSession s, int hueco) {
		PlayerHotbarPacket p = new PlayerHotbarPacket();
		p.setContainerId(ContainerId.INVENTORY);
		p.setSelectedHotbarSlot(hueco);
		p.setSelectHotbarSlot(true);
		s.sendUpstreamPacket(p);
	}

	private static final class Elige extends PacketTranslator<MobEquipmentPacket> {
		private final PacketTranslator<MobEquipmentPacket> original;

		private Elige(PacketTranslator<MobEquipmentPacket> original) {
			this.original = original;
		}

		@Override
		public void translate(GeyserSession s, MobEquipmentPacket p) {
			if (!puestas(s)) {
				this.original.translate(s, p);
			} else if (p.getContainerId() == ContainerId.INVENTORY && p.getHotbarSlot() != NINGUNA) {
				elige(s, NINGUNA);
				Teclas.toque(s.javaUuid(), p.getHotbarSlot());
			}
		}
	}

	/** Con las teclas puestas se sigue pudiendo abrir una puerta o hablar con alguien: se cuenta con el hueco y el objeto de verdad. Tirar objetos, no: no sería el que se ve. */
	private static final class Usa extends PacketTranslator<InventoryTransactionPacket> {
		private final PacketTranslator<InventoryTransactionPacket> original;

		private Usa(PacketTranslator<InventoryTransactionPacket> original) {
			this.original = original;
		}

		@Override
		public void translate(GeyserSession s, InventoryTransactionPacket p) {
			if (puestas(s)) {
				if (p.getTransactionType() == InventoryTransactionType.NORMAL) {
					disfraza(s);
					return;
				}
				p.setHotbarSlot(s.getPlayerInventory().getHeldItemSlot());
				p.setItemInHand(s.getPlayerInventory().getItemInHand().getItemData(s));
			}
			this.original.translate(s, p);
		}
	}
}
