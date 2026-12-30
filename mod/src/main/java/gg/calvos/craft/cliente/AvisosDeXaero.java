package gg.calvos.craft.cliente;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

/**
 * Los mapas de Xaero descargan de Internet los avisos para donar que muestran en sus ajustes. Su propia opción de acceso a Internet los quita.
 * El modpack ya la trae desactivada, pero solo sirve para instalaciones nuevas: aquí se desactiva una vez a quien ya jugaba. Si alguien la
 * vuelve a activar, se respeta. Se hace antes de cargar los mods porque Xaero lee su archivo al iniciarse.
 */
public final class AvisosDeXaero implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		FabricLoader fabric = FabricLoader.getInstance();
		if (fabric.getEnvironmentType() != EnvType.CLIENT || !fabric.isModLoaded("xaerolib")) {
			return;
		}
		Path marca = fabric.getConfigDir().resolve("calvoscraft-xaero.txt");
		if (Files.exists(marca)) {
			return;
		}
		try {
			Path archivo = fabric.getConfigDir().resolve("xaero/lib/common.cfg");
			if (Files.exists(archivo)) {
				String antes = Files.readString(archivo);
				String despues = antes.replaceAll("(?m)^(\\s*allow_internet_access\\s*=\\s*)true\\s*?$", "$1false");
				if (!despues.equals(antes)) {
					Path nuevo = archivo.resolveSibling("common.cfg.nuevo");
					Files.writeString(nuevo, despues);
					Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING);
				}
			}
			Files.writeString(marca, "Los avisos para donar de los mapas de Xaero ya se han desactivado. Si eliminas este archivo, se desactivarán de nuevo.\n");
		} catch (Exception e) {
			LoggerFactory.getLogger("CalvosCraft").warn("No se han podido desactivar los avisos de los mapas", e);
		}
	}
}
