package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Administradores;
import gg.calvos.craft.juego.Camino;
import gg.calvos.craft.juego.Combate;
import gg.calvos.craft.juego.Consejos;
import gg.calvos.craft.juego.Escritura;
import gg.calvos.craft.juego.Fallos;
import gg.calvos.craft.juego.Juegos;
import gg.calvos.craft.juego.Llamadas;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Nombres;
import gg.calvos.craft.juego.Ordenes;
import gg.calvos.craft.juego.Sesion;
import gg.calvos.craft.juego.Texto;
import gg.calvos.craft.juego.Viajes;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
abstract class CommandsMixin {
	@Shadow @Final private CommandDispatcher<CommandSourceStack> dispatcher;

	@Shadow
	private static <S> void fillUsableCommands(CommandNode<S> origen, CommandNode<S> destino, S quien, Map<CommandNode<S>, CommandNode<S>> hechos) {
		throw new AssertionError();
	}

	/** De la ventana que abra se sabrá con qué orden se ha abierto. */
	@WrapMethod(method = "performCommand")
	private void calvoscraft$camino(ParseResults<CommandSourceStack> orden, String texto, Operation<Void> original) {
		if (orden.getContext().getSource().getEntity() instanceof ServerPlayer j && CalvosCraft.servidor() != null && CalvosCraft.servidor().isSameThread()) {
			Camino.orden(j, texto, () -> original.call(orden, texto));
		} else {
			original.call(orden, texto);
		}
	}

	@Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$viajes(ParseResults<CommandSourceStack> orden, String texto, CallbackInfo ci) {
		CommandSourceStack quien = orden.getContext().getSource();
		if (!(quien.getEntity() instanceof ServerPlayer j) || !Sesion.iniciada(j)) {
			return;
		}
		// Vale lo que se ha entendido, que puede no ser lo que se ha escrito letra por letra (ver Ordenes.corregir).
		var partes = orden.getContext().getNodes();
		String raiz = partes.isEmpty() ? Commands.trimOptionalPrefix(texto).split(" ", 2)[0] : partes.getFirst().getNode().getName();
		raiz = raiz.substring(raiz.indexOf(':') + 1);
		String parte = partes.size() > 1 ? partes.get(1).getNode().getName() : "";
		Consejos.usar(j, raiz, parte);
		if (Ordenes.atender(j, quien, raiz, parte)) {
			ci.cancel();
			return;
		}
		if (Administradores.revisar(j, quien, raiz, parte, Commands.trimOptionalPrefix(texto))) {
			ci.cancel();
			return;
		}
		if (Escritura.explicar(j, quien, raiz, orden) || Fallos.explicar(j, quien, orden, this.dispatcher)) {
			ci.cancel();
			return;
		}
		raiz = raiz.equals("amigos") && Llamadas.PARTES.contains(parte) ? "voicechat" : Nombres.original(raiz, parte); // Contestar una llamada vale donde vale hablar.
		if (Juegos.impide(j, raiz)) {
			ci.cancel();
		} else if (Combate.prohibido(j, raiz)) {
			j.sendSystemMessage(Texto.aviso("&cEstás en combate: no puedes viajar hasta que termine."));
			ci.cancel();
		} else if ((raiz.equals("enderchest") || raiz.equals("ec")) && Obra.activa(j)) {
			Obra.impide(j);
			ci.cancel();
		} else if (Viajes.atender(j, raiz)) {
			ci.cancel();
		}
	}

	/** La lista de comandos que se ofrece a cada jugador. */
	@WrapOperation(method = "fillUsableCommands", at = @At(value = "INVOKE", target = "Lcom/mojang/brigadier/tree/CommandNode;canUse(Ljava/lang/Object;)Z", remap = false))
	private static <S> boolean calvoscraft$visibles(CommandNode<S> parte, Object quien, Operation<Boolean> original, CommandNode<S> padre) {
		return original.call(parte, quien) && (!(quien instanceof CommandSourceStack q) || Ordenes.ve(padre, parte, q));
	}

	/** Los botones usan partes que no se ofrecen: con esto, el juego de cada jugador las da por buenas y no pide confirmarlas. */
	@Inject(method = "fillUsableCommands", at = @At("TAIL"))
	private static <S> void calvoscraft$deLosBotones(CommandNode<S> origen, CommandNode<S> destino, S quien, Map<CommandNode<S>, CommandNode<S>> hechos, CallbackInfo ci) {
		if (quien instanceof CommandSourceStack q && Ordenes.guarda(origen, q)) {
			destino.addChild(RequiredArgumentBuilder.<S, String>argument("opción", StringArgumentType.greedyString()).executes(c -> 0).build());
		}
	}

	/** Los argumentos, en español: «<nombre>» y no «<name>». */
	@WrapOperation(method = "fillUsableCommands", at = @At(value = "INVOKE", target = "Lcom/mojang/brigadier/tree/CommandNode;createBuilder()Lcom/mojang/brigadier/builder/ArgumentBuilder;", remap = false))
	private static <S> ArgumentBuilder<S, ?> calvoscraft$enEspanol(CommandNode<S> parte, Operation<ArgumentBuilder<S, ?>> original, CommandNode<S> padre) {
		return Escritura.enEspanol(padre, parte, original.call(parte));
	}

	/** Un comando visible puede ser el atajo de otro que no lo es: se manda con su contenido, sin que el otro salga en la lista. */
	@WrapOperation(method = "fillUsableCommands", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
	private static <S> Object calvoscraft$atajos(
		Map<CommandNode<S>, CommandNode<S>> hechos, Object cual, Operation<Object> original, CommandNode<S> padre, CommandNode<S> destino, S quien
	) {
		Object hecho = original.call(hechos, cual);
		if (hecho != null || !(cual instanceof CommandNode<?>)) {
			return hecho;
		}
		@SuppressWarnings("unchecked")
		CommandNode<S> oculto = (CommandNode<S>) cual;
		if (!oculto.canUse(quien)) {
			return null;
		}
		CommandNode<S> copia = oculto.createBuilder().build();
		hechos.put(oculto, copia);
		fillUsableCommands(oculto, copia, quien, hechos);
		return copia;
	}
}
