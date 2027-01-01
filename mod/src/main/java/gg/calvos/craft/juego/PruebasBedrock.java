package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** PROVISIONAL: recorre los menús de Bedrock sin ratón, para las pruebas en el PC. Quitar antes de la entrega. */
final class PruebasBedrock {
	private PruebasBedrock() {
	}

	static void registrar(CommandDispatcher<CommandSourceStack> d) {
		d.register(literal("bp").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
			.then(literal("pulsar").then(argument("n", IntegerArgumentType.integer(1)).executes(c -> pulsar(c.getSource(), IntegerArgumentType.getInteger(c, "n") - 1))))
			.then(literal("boton").then(argument("nombre", StringArgumentType.greedyString()).executes(c -> boton(c.getSource(), StringArgumentType.getString(c, "nombre")))))
			.then(literal("escribir").then(argument("texto", StringArgumentType.greedyString()).executes(c -> escribir(c.getSource(), StringArgumentType.getString(c, "texto")))))
			.then(literal("mandar").then(argument("archivo", StringArgumentType.word()).executes(c -> mandar(c.getSource(), StringArgumentType.getString(c, "archivo")))))
			.then(literal("caja").then(argument("cual", StringArgumentType.word()).executes(c -> caja(c.getSource(), StringArgumentType.getString(c, "cual")))))
			.then(literal("cerrar").executes(c -> cerrar(c.getSource())))
			.then(literal("ver").executes(c -> ver(c.getSource())))
			.then(literal("tocar").executes(c -> tocar(c.getSource()))));
	}

	private static int decir(CommandSourceStack f, String t) {
		f.sendSuccess(() -> Component.literal(t), false);
		return 1;
	}

	private static int ver(CommandSourceStack f) {
		ServerPlayer j = f.getPlayer();
		Formularios.Prueba p = j == null || !Formularios.ocupado(j) ? null : Formularios.PRUEBAS.get(j.getUUID());
		if (p == null) {
			return decir(f, "(sin menú)");
		}
		StringBuilder s = new StringBuilder("== ").append(p.titulo()).append(" ==\n").append(p.texto());
		for (int i = 0; i < p.botones().size(); i++) {
			s.append("\n").append(i + 1).append(") ").append(p.botones().get(i).replace("\n", " / "));
		}
		return decir(f, s.toString().replaceAll("§.", ""));
	}

	private static int pulsar(CommandSourceStack f, int n) {
		ServerPlayer j = f.getPlayer();
		Formularios.Prueba p = j == null ? null : Formularios.PRUEBAS.get(j.getUUID());
		if (p == null || p.pulsar() == null || n >= p.botones().size()) {
			return decir(f, "(no hay ese botón)");
		}
		responder(j, () -> p.pulsar().accept(n));
		return decir(f, "pulsado: " + p.botones().get(n).replace("\n", " / ").replaceAll("§.", ""));
	}

	/** Cierra el menú y, medio segundo después, contesta: como con el dedo, que el juego lo quita antes de avisar. */
	private static void responder(ServerPlayer j, Runnable r) {
		Formularios.MUDOS.add(j.getUUID());
		Formularios.emisor.cerrar(j.getUUID());
		java.util.concurrent.CompletableFuture.delayedExecutor(500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
			Formularios.MUDOS.remove(j.getUUID());
			r.run();
		});
	}

	private static int boton(CommandSourceStack f, String nombre) {
		ServerPlayer j = f.getPlayer();
		Formularios.Prueba p = j == null ? null : Formularios.PRUEBAS.get(j.getUUID());
		if (p != null) {
			for (int i = 0; i < p.botones().size(); i++) {
				if (p.botones().get(i).replaceAll("§.", "").toLowerCase().startsWith(nombre.toLowerCase())) {
					return pulsar(f, i);
				}
			}
		}
		return decir(f, "(no hay ningún botón «" + nombre + "»)");
	}

	private static int escribir(CommandSourceStack f, String texto) {
		ServerPlayer j = f.getPlayer();
		Formularios.Prueba p = j == null ? null : Formularios.PRUEBAS.get(j.getUUID());
		if (p == null || p.escribir() == null) {
			return decir(f, "(no hay casillas)");
		}
		responder(j, () -> p.escribir().accept(List.of(texto.split("\\|"))));
		return decir(f, "escrito");
	}

	/** Un formulario escrito en bp/ARCHIVO.json, con el mismo formato que lee herramientas/visor_bedrock.py. */
	private static int mandar(CommandSourceStack f, String archivo) {
		ServerPlayer j = f.getPlayer();
		if (j == null) {
			return 0;
		}
		try (var e = java.nio.file.Files.newBufferedReader(java.nio.file.Path.of("bp", archivo + ".json"))) {
			var o = com.google.gson.JsonParser.parseReader(e).getAsJsonObject();
			List<String[]> l = new java.util.ArrayList<>();
			o.getAsJsonArray("botones").forEach(b -> {
				var a = b.getAsJsonArray();
				l.add(new String[] {a.get(0).getAsString(), a.size() < 2 || a.get(1).isJsonNull() ? null : a.get(1).getAsString()});
			});
			Formularios.emisor.lista(j.getUUID(), o.get("titulo").getAsString(), o.get("texto").getAsString(), l, n -> j.sendSystemMessage(Component.literal("botón " + n)));
			return decir(f, "mandado");
		} catch (java.io.IOException x) {
			return decir(f, x.toString());
		}
	}

	private record Caja(net.minecraft.world.inventory.MenuType<?> tipo, String titulo) {
	}

	private static final java.util.Map<String, Caja> CAJAS = new java.util.LinkedHashMap<>();

	static {
		CAJAS.put("baul", new Caja(net.minecraft.world.inventory.MenuType.GENERIC_9x3, "&fMi baúl\n&fPágina 1 de 3"));
		CAJAS.put("mochila", new Caja(net.minecraft.world.inventory.MenuType.GENERIC_9x4, "&fMochila grande\n&f27 huecos para llevar contigo"));
		CAJAS.put("paquete", new Caja(net.minecraft.world.inventory.MenuType.GENERIC_9x6, "&fPaquete para Calvito\n&fIntroduce hasta 6 objetos y envíalo"));
		CAJAS.put("lab", new Caja(net.minecraft.world.inventory.MenuType.CRAFTER_3x3, "&fMi baúl\n&fPágina 1 de 3"));
		CAJAS.put("cofre", new Caja(net.minecraft.world.inventory.MenuType.GENERIC_9x3, "Cofre"));
		CAJAS.put("doble", new Caja(net.minecraft.world.inventory.MenuType.GENERIC_9x6, "Cofre grande"));
		CAJAS.put("mesa", new Caja(net.minecraft.world.inventory.MenuType.CRAFTING, "Fabricación"));
		CAJAS.put("horno", new Caja(net.minecraft.world.inventory.MenuType.FURNACE, "Horno"));
		CAJAS.put("yunque", new Caja(net.minecraft.world.inventory.MenuType.ANVIL, "Reparar y nombrar"));
		CAJAS.put("encantar", new Caja(net.minecraft.world.inventory.MenuType.ENCHANTMENT, "Encantar"));
		CAJAS.put("pociones", new Caja(net.minecraft.world.inventory.MenuType.BREWING_STAND, "Soporte para pociones"));
		CAJAS.put("telar", new Caja(net.minecraft.world.inventory.MenuType.LOOM, "Telar"));
		CAJAS.put("cortapiedras", new Caja(net.minecraft.world.inventory.MenuType.STONECUTTER, "Cortapiedras"));
		CAJAS.put("cartografia", new Caja(net.minecraft.world.inventory.MenuType.CARTOGRAPHY_TABLE, "Mesa de cartografía"));
		CAJAS.put("afilador", new Caja(net.minecraft.world.inventory.MenuType.GRINDSTONE, "Reparar y desencantar"));
		CAJAS.put("herreria", new Caja(net.minecraft.world.inventory.MenuType.SMITHING, "Mejorar equipo"));
		CAJAS.put("faro", new Caja(net.minecraft.world.inventory.MenuType.BEACON, "Faro"));
		CAJAS.put("tolva", new Caja(net.minecraft.world.inventory.MenuType.HOPPER, "Tolva"));
		CAJAS.put("soltador", new Caja(net.minecraft.world.inventory.MenuType.GENERIC_3x3, "Soltador"));
		CAJAS.put("fabricador", new Caja(net.minecraft.world.inventory.MenuType.CRAFTER_3x3, "Fabricador"));
	}

	/** Una ventana de Minecraft vacía, o el inventario. */
	private static int caja(CommandSourceStack f, String cual) {
		ServerPlayer j = f.getPlayer();
		Caja c = CAJAS.get(cual);
		if (j == null || c == null && !cual.equals("inventario")) {
			return decir(f, "inventario, " + String.join(", ", CAJAS.keySet()));
		}
		if (c == null) {
			AvisosBedrock.inventario.accept(j.getUUID());
		} else if (cual.equals("paquete")) {
			MenuEnvio.abrir(j, j.getUUID());
		} else {
			j.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventario, q) -> c.tipo.create(id, inventario), Texto.de(c.titulo)));
		}
		return decir(f, "abierta: " + cual);
	}

	private static int cerrar(CommandSourceStack f) {
		ServerPlayer j = f.getPlayer();
		if (j != null) {
			j.closeContainer();
			Formularios.emisor.cerrar(j.getUUID());
		}
		return decir(f, "cerrado");
	}

	/** Lo mismo que un clic derecho hacia donde se mira. */
	private static int tocar(CommandSourceStack f) {
		ServerPlayer j = f.getPlayer();
		if (j == null) {
			return 0;
		}
		Vec3 ojo = j.getEyePosition(), hacia = ojo.add(j.getViewVector(1).scale(5));
		HitResult b = j.pick(5, 1, false);
		double lejos = b.getType() == HitResult.Type.MISS ? 25 : b.getLocation().distanceToSqr(ojo);
		EntityHitResult e = ProjectileUtil.getEntityHitResult(j, ojo, hacia, j.getBoundingBox().inflate(6), x -> x.isPickable() && x.getType() != net.minecraft.world.entity.EntityTypes.END_CRYSTAL, lejos);
		if (e != null) {
			var r = net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(j, j.level(), InteractionHand.MAIN_HAND, e.getEntity(), e);
			return decir(f, "criatura " + e.getEntity().getName().getString() + " " + r);
		}
		if (b instanceof BlockHitResult g && b.getType() == HitResult.Type.BLOCK) {
			var r = j.gameMode.useItemOn(j, j.level(), j.getMainHandItem(), InteractionHand.MAIN_HAND, g);
			return decir(f, "bloque " + g.getBlockPos().toShortString() + " " + j.level().getBlockState(g.getBlockPos()).getBlock().getName().getString() + " " + r);
		}
		return decir(f, "(nada delante)");
	}
}
