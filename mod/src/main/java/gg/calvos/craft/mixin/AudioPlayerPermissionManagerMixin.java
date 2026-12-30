package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

/** Las subidas de AudioPlayer quedan para los administradores. Los jugadores usan /musica, que aplica los límites de Canciones. */
@Pseudo
@Mixin(targets = "de.maxhenkel.audioplayer.permission.AudioPlayerPermissionManager", remap = false)
abstract class AudioPlayerPermissionManagerMixin {
	@Unique
	private static final Set<String> CALVOSCRAFT$RESERVADAS = Set.of("audioplayer:upload.filebin", "audioplayer:upload.url", "audioplayer:upload.serverfile", "audioplayer:upload.web");

	@WrapMethod(method = "hasPermission(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;)Z")
	private boolean calvoscraft$reservadas(CommandSourceStack quien, String permiso, Operation<Boolean> original) {
		if (quien.isPlayer() && CALVOSCRAFT$RESERVADAS.contains(permiso)) {
			return quien.getPlayer().checkPermission(Identifier.parse(permiso), PermissionLevel.ADMINS);
		}
		return original.call(quien, permiso);
	}
}
