package gg.calvos.craft.juego;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import gg.calvos.craft.CalvosCraft;
import java.util.UUID;

/** El enlace de {@link Llamadas} con Simple Voice Chat. Solo lo carga él, desde fabric.mod.json: sin el chat de voz, esta clase no se toca. */
public final class Telefonia implements VoicechatPlugin, Llamadas.Telefono {
	/** Lo más largo que admite el nombre de un grupo. */
	private static final int NOMBRE = 24;
	private VoicechatServerApi voz;

	@Override
	public String getPluginId() {
		return CalvosCraft.ID;
	}

	@Override
	public void registerEvents(EventRegistration r) {
		r.registerEvent(VoicechatServerStartedEvent.class, e -> {
			this.voz = e.getVoicechat();
			Llamadas.con(this);
		});
	}

	@Override
	public boolean tiene(UUID quien) {
		VoicechatConnection c = this.voz.getConnectionOf(quien);
		return c != null && c.isInstalled();
	}

	@Override
	public boolean puede(UUID quien) {
		VoicechatConnection c = this.voz.getConnectionOf(quien);
		return c != null && c.isInstalled() && c.isConnected() && !c.isDisabled();
	}

	@Override
	public UUID grupo(UUID quien) {
		VoicechatConnection c = this.voz.getConnectionOf(quien);
		Group g = c == null ? null : c.getGroup();
		return g == null ? null : g.getId();
	}

	/** Oculto y con contraseña: solo entra quien contesta, o a quien inviten después los que ya están. Simple Voice Chat no lo registra hasta que entra alguien. */
	@Override
	public UUID crear(String nombre, UUID quien) {
		Group g = this.voz.groupBuilder().setName(nombre.substring(0, Math.min(NOMBRE, nombre.length()))).setPassword(UUID.randomUUID().toString().substring(0, 8)).setHidden(true).setPersistent(false).setType(Group.Type.NORMAL).build();
		VoicechatConnection c = this.voz.getConnectionOf(quien);
		if (c != null) {
			c.setGroup(g);
		}
		return g.getId().equals(this.grupo(quien)) ? g.getId() : null;
	}

	@Override
	public void poner(UUID quien, UUID grupo) {
		VoicechatConnection c = this.voz.getConnectionOf(quien);
		if (c != null) {
			c.setGroup(grupo == null ? null : this.voz.getGroup(grupo));
		}
	}
}
