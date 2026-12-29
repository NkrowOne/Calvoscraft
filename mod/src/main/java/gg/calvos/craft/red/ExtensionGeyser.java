package gg.calvos.craft.red;

import gg.calvos.craft.ciudad.NoriaBedrock;
import gg.calvos.craft.ciudad.Senales;
import java.util.UUID;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.util.Identifier;

/**
 * Enseña a Geyser las entidades propias que dibuja el paquete de servidor/bedrock. La carga Geyser, no Fabric: ver {@link PrepararGeyser}.
 */
public final class ExtensionGeyser implements Extension {
	private static final CustomEntityDefinition NORIA = CustomEntityDefinition.of(Identifier.of("calvoscraft:noria"));
	private static final CustomEntityDefinition SENAL = CustomEntityDefinition.of(Identifier.of("calvoscraft:senal"));

	private GeyserIntEntityProperty fase;
	private GeyserIntEntityProperty cual;

	@Subscribe
	public void entidades(GeyserDefineEntitiesEvent e) {
		e.register(NORIA);
		e.register(SENAL);
	}

	@Subscribe
	public void propiedades(GeyserDefineEntityPropertiesEvent e) {
		this.fase = e.registerIntegerProperty(NORIA.identifier(), Identifier.of("calvoscraft:fase"), 0, 255, 0);
		this.cual = e.registerIntegerProperty(SENAL.identifier(), Identifier.of("calvoscraft:senal"), 0, Senales.cuantos(), 0);
		NoriaBedrock.avisador = this::avisar;
	}

	@Subscribe
	public void aparece(ServerSpawnEntityEvent e) {
		if (NoriaBedrock.ID.equals(e.uuid())) {
			e.definition(NORIA);
			e.preSpawnConsumer(noria -> {
				noria.override(GeyserEntityDataTypes.WIDTH, 0F);
				noria.override(GeyserEntityDataTypes.HEIGHT, 0F);
				noria.updateProperty(this.fase, NoriaBedrock.fase());
			});
			return;
		}
		int puesto = Senales.puesto(e.uuid());
		if (puesto > 0) {
			e.definition(SENAL);
			e.preSpawnConsumer(senal -> {
				senal.override(GeyserEntityDataTypes.WIDTH, 0F);
				senal.override(GeyserEntityDataTypes.HEIGHT, 0F);
				senal.updateProperty(this.cual, puesto);
			});
		}
	}

	private void avisar(UUID jugador, int nueva) {
		GeyserConnection c = this.geyserApi().connectionByUuid(jugador);
		GeyserEntity noria = c == null ? null : c.entities().byUuid(NoriaBedrock.ID);
		if (noria != null) {
			noria.updateProperty(this.fase, nueva);
		}
	}
}
