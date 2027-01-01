package gg.calvos.craft.juego;

import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockBoundAttachment;
import eu.pb4.polymer.virtualentity.api.elements.InteractionElement;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.TextDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Globo;
import gg.calvos.craft.ciudad.ParcelasBedrock;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.TextosBedrock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/**
 * La entrada de cada parcela: un arco sobre el camino, con una placa que cuelga y dice de quién es.
 * Los bloques los coloca el dibujo de la ciudad y no se ven ni estorban; dos de ellos sostienen el arco y las letras, y los demás son lo que ve quien no tiene los gráficos.
 */
public final class Entradas extends Block implements PolymerBlock, BlockWithElementHolder {
	public static final EnumProperty<Pieza> PIEZA = EnumProperty.create("pieza", Pieza.class);
	private static final Map<BlockPos, Plano.Parcela> SITIOS = Plano.PARCELAS.stream().collect(Collectors.toUnmodifiableMap(Entradas::letras, Function.identity()));
	/** La placa, en bloques: ancho que pueden ocupar las letras y alto. */
	private static final float ANCHO = 2.95F, ALTO = 0.85F;
	private static final int CREMA = 0xFFF3D9, VERDE = 0xA6F08C, ARENA = 0xE6D3AE;

	public enum Pieza implements StringRepresentable {
		PERGOLA, LETRAS, POSTE, TECHO;

		@Override
		public String getSerializedName() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	private Entradas(Properties p) {
		super(p);
		this.registerDefaultState(this.defaultBlockState().setValue(PIEZA, Pieza.TECHO));
	}

	public static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "entrada"));
		Registry.register(BuiltInRegistries.BLOCK, clave, new Entradas(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noCollision().noLootTable().strength(-1, 3600000)));
	}

	private static BlockPos letras(Plano.Parcela p) {
		return p.umbral().offset(-1, 3, 0);
	}

	/** El bloque normal que ve en su lugar quien no tiene los gráficos. */
	public static String normal(BlockState b) {
		return b.getValue(PIEZA) == Pieza.POSTE ? "dark_oak_fence" : "dark_oak_slab[type=top]";
	}

	/** @param dueno nombre del dueño, o null si está libre */
	static void escribir(ServerLevel nivel, Plano.Parcela p, String dueno) {
		ParcelasBedrock.vestir(p);
		BlockPos letras = letras(p);
		for (BlockPos pos : List.of(letras, letras.east())) {
			BlockBoundAttachment aqui = BlockBoundAttachment.get(nivel, pos);
			if (aqui != null && aqui.holder() instanceof Placa placa) {
				placa.escribir(p, dueno);
				placa.tick();
			}
		}
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(PIEZA);
	}

	@Override
	protected VoxelShape getShape(BlockState estado, BlockGetter nivel, BlockPos pos, CollisionContext quien) {
		return Shapes.empty();
	}

	@Override
	public BlockState getPolymerBlockState(BlockState estado, PacketContext quien) {
		return Blocks.AIR.defaultBlockState();
	}

	@Override
	public ElementHolder createElementHolder(ServerLevel nivel, BlockPos pos, BlockState estado) {
		Placa placa = switch (estado.getValue(PIEZA)) {
			case LETRAS -> new Letras();
			case PERGOLA -> new Pergola();
			default -> null;
		};
		Plano.Parcela p = placa == null ? null : SITIOS.get(placa instanceof Letras ? pos : pos.west());
		if (p == null) {
			return null;
		}
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		placa.escribir(p, t == null ? null : Parcelas.nombre(t.dueno));
		return placa;
	}

	@Override
	public boolean tickElementHolder(ServerLevel nivel, BlockPos pos, BlockState estado) {
		return estado.getValue(PIEZA) == Pieza.LETRAS;
	}

	/** Las medidas de aquí en adelante son las de herramientas/generar_entrada.py. */
	private abstract static class Placa extends ElementHolder {
		abstract void escribir(Plano.Parcela p, String dueno);

		static UUID de(Plano.Parcela p) {
			Parcelas.Titulo t = Parcelas.titulo(p.id());
			return t == null ? null : t.dueno;
		}

		/** @param lado de cada bloque al centro de la entrada */
		TextDisplayElement linea(double lado, double alto, double cerca) {
			TextDisplayElement t = new TextDisplayElement() {
				/** Polymer no lo retira de la pantalla al dejar de ser visible para alguien: sin esto, al estrenar parcela se leían las dos líneas, una encima de otra. */
				@Override
				public void stopWatching(ServerPlayer j, Consumer<Packet<ClientGamePacketListener>> envia) {
					super.stopWatching(j, envia);
					envia.accept(new ClientboundRemoveEntitiesPacket(this.getEntityId()));
				}
			};
			t.setLineWidth(1000);
			t.setBackground(0);
			t.setShadow(true);
			t.setBrightness(Brightness.FULL_BRIGHT);
			t.setViewRange(0.8F);
			t.setYaw(cerca > 0 ? 0 : 180);
			t.setOffset(new Vec3(lado, alto, cerca));
			return this.addElement(t);
		}

		static void poner(TextDisplayElement t, String texto, int color, float tamano) {
			t.setText(Component.literal(texto).withColor(color));
			t.setScale(new Vector3f(Math.min(tamano, ANCHO / (Globo.medir(texto) * 0.025F))));
		}

		static String datos(Plano.Parcela p, String dueno) {
			Parcelas.Titulo t = Parcelas.titulo(p.id());
			String precio = t != null && t.venta > 0 ? " · En venta: ¤" + Texto.numero(t.venta) : dueno != null ? "" : p.tamano().precio == 0 ? " · Gratis" : " · ¤" + p.tamano().precio;
			return "Parcela " + p.id() + " · " + p.lado() + "×" + p.lado() + precio;
		}

		/** Para Bedrock, donde la letra no se puede encoger y lo demás se saldría de la placa. */
		static String corto(Plano.Parcela p, String dueno) {
			Parcelas.Titulo t = Parcelas.titulo(p.id());
			return "N.º " + p.id() + (t != null && t.venta > 0 ? " · En venta" : dueno != null ? "" : p.tamano().precio == 0 ? " · Gratis" : " · ¤" + p.tamano().precio);
		}

		/** Lo que lee su dueño en lugar de los datos, que ya conoce. */
		static String gestion(Plano.Parcela p) {
			return "N.º " + p.id() + " · Clic derecho: permisos y opciones";
		}

		/** Cada jugador ve una de las dos líneas: el dueño, la suya. */
		static void repartir(TextDisplayElement todos, TextDisplayElement suya, Plano.Parcela p, Predicate<ServerPlayer> quienes) {
			UUID id = de(p);
			todos.setVisibilityPredicate(j -> quienes.test(j) && !j.getUUID().equals(id));
			suya.setVisibilityPredicate(j -> quienes.test(j) && j.getUUID().equals(id));
		}

		static void nombre(TextDisplayElement t, String dueno) {
			poner(t, dueno == null ? "Libre" : dueno, dueno == null ? VERDE : CREMA, 1.55F);
		}
	}

	/** El nombre y la zona que recoge los clics: es lo único que también ve quien no tiene los gráficos. */
	public static final class Letras extends Placa {
		private final TextDisplayElement nombre = this.linea(0.5, -0.72, 0.08);
		/** En Bedrock el texto siempre mira al jugador y tiene un solo tamaño: el nombre y los datos van juntos. */
		private final TextDisplayElement enBedrock = this.linea(0.5, -0.86, 0.08), suyoEnBedrock = this.linea(0.5, -0.86, 0.08);
		private Plano.Parcela parcela;
		private boolean primera = true;

		/** A quiénes de Bedrock les tapa el nombre una pared, que allí no lo escondería. */
		private Set<UUID> tapados = Set.of();
		private final Map<UUID, Integer> vistos = new HashMap<>();

		private Letras() {
			this.nombre.setVisibilityPredicate(j -> !Bedrock.es(j));
			this.enBedrock.setVisibilityPredicate(j -> false);
			this.suyoEnBedrock.setVisibilityPredicate(j -> false);
			// Tan ancha como la placa y con fondo hacia la calle: el juego solo deja tocar algo a tres bloques, y así responde desde donde se lee.
			InteractionElement zona = new InteractionElement(new VirtualElement.InteractionHandler() {
				@Override
				public void interact(ServerPlayer j, InteractionHand mano, Vec3 donde, boolean agachado) {
					if (mano == InteractionHand.MAIN_HAND && Sesion.iniciada(j)) {
						Ventanas.parcela(j, Letras.this.parcela);
					}
				}
			});
			zona.setSize(3.24F, ALTO);
			zona.setResponse(true);
			zona.setOffset(new Vec3(0.5, -1.1, 1.08));
			this.addElement(zona);
		}

		@Override
		protected void onTick() {
			if (this.getAttachment().getWorld().getServer().getTickCount() % 8 != 0) {
				return;
			}
			Set<UUID> ahora = new HashSet<>();
			for (var red : this.getWatchingPlayers()) {
				UUID quien = red.player.getUUID();
				if (Bedrock.es(red.player) && this.vistos.merge(quien, TextosBedrock.hasta(red.player, this.enBedrock.getCurrentPos(), this.vistos.getOrDefault(quien, 0)), (antes, nuevo) -> nuevo) == 0) {
					ahora.add(quien);
				}
			}
			if (this.primera || !ahora.equals(this.tapados)) {
				this.primera = false;
				this.tapados = ahora;
				repartir(this.enBedrock, this.suyoEnBedrock, this.parcela, j -> Bedrock.es(j) && !ahora.contains(j.getUUID()));
			}
		}

		@Override
		void escribir(Plano.Parcela p, String dueno) {
			this.parcela = p;
			nombre(this.nombre, dueno);
			this.primera = true; // Puede haber cambiado de dueño.
			this.enBedrock.setText(enBedrock(dueno, corto(p, dueno)));
			this.suyoEnBedrock.setText(enBedrock(dueno, "Toca para gestionarla"));
		}

		private static Component enBedrock(String dueno, String debajo) {
			return Component.literal(dueno == null ? "Libre" : dueno).withColor(dueno == null ? VERDE : CREMA).append(Component.literal("\n" + debajo).withColor(ARENA));
		}
	}

	private static final class Pergola extends Placa {
		private final TextDisplayElement datos = this.linea(-0.5, -0.99, 0.08), suyo = this.linea(-0.5, -0.99, 0.08), detras = this.linea(-0.5, -0.85, -0.08);

		private final ItemDisplayElement e = new ItemDisplayElement();
		private String modelo;

		private Pergola() {
			this.e.setOffset(new Vec3(-0.5, -1.5, 0));
			this.e.setScale(new Vector3f(2));
			this.e.setBrightness(new Brightness(11, 15));
			this.addElement(this.e);
		}

		@Override
		void escribir(Plano.Parcela p, String dueno) {
			this.vestir(Caprichos.modelo(dueno == null ? null : de(p)));
			poner(this.datos, datos(p, dueno), ARENA, 0.8F);
			poner(this.suyo, gestion(p), ARENA, 0.8F);
			repartir(this.datos, this.suyo, p, j -> true);
			nombre(this.detras, dueno);
		}

		/** El estilo que ha elegido el dueño. */
		private void vestir(String modelo) {
			if (!modelo.equals(this.modelo)) {
				this.modelo = modelo;
				ItemStack i = new ItemStack(Items.PAPER);
				i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo));
				this.e.setItem(i);
			}
		}
	}
}
