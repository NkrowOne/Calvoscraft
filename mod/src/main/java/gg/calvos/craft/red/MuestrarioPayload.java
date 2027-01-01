package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Lo que enseñan nuestras pestañas del modo creativo (juego/Muestrario), para el modpack. @param grupos lo de cada {@link Grupo}, en su orden */
public record MuestrarioPayload(List<List<ItemStack>> grupos) implements CustomPacketPayload {
	public static final Type<MuestrarioPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "muestrario"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MuestrarioPayload> STREAM_CODEC = ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(2000)).apply(ByteBufCodecs.list(20)).map(MuestrarioPayload::new, MuestrarioPayload::grupos);

	/** Cada pestaña. El orden es el de la ventana. @param icono nuestro modelo, o el objeto de Minecraft */
	public enum Grupo {
		ARMAS("Armas y escudos", "calvoscraft:arma/dragon"), ASPECTOS("Aspectos de armas", "calvoscraft:arma/katana_oro"), INSTRUMENTOS("Instrumentos", "calvoscraft:arma/guitarra"), JUGUETES("Juguetes y complementos", "calvoscraft:arma/balon"),
		GORROS("Gorros y mochilas", "calvoscraft:gorro_copa"), CIUDAD("Comida de la ciudad", "calvoscraft:arma/pizza"), FOTOS("Tus fotos", "calvoscraft:foto");

		public final String nombre, icono;

		Grupo(String nombre, String icono) {
			this.nombre = nombre;
			this.icono = icono;
		}

		public String clave() {
			return this.name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	@Override
	public Type<MuestrarioPayload> type() {
		return TYPE;
	}
}
