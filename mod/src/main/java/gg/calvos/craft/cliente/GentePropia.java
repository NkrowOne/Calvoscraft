package gg.calvos.craft.cliente;

import gg.calvos.craft.red.AvisoMapaPayload;
import gg.calvos.craft.red.GentePayload;
import gg.calvos.craft.red.MisAmigosPayload;
import gg.calvos.craft.red.PermisosPayload;
import gg.calvos.craft.red.PideGentePayload;
import gg.calvos.craft.red.PideGentePayload.Que;
import gg.calvos.craft.red.SitioPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Los amigos y los sitios que envían, tal como los manda el servidor (juego/Amigos.java). Aparte del mapa, para que se puedan recibir aunque falte Xaero. */
final class GentePropia {
	/** Los sitios que se conservan mientras dure la partida. */
	private static final int CABEN = 8;
	static final GentePayload NADIE = new GentePayload(false, List.of(), "", List.of());
	static GentePayload gente = NADIE;
	/** Quién construye con quién, o null mientras no lo diga el servidor: uno anterior no lo hace. */
	static PermisosPayload permisos;
	/** Del más nuevo al más antiguo. */
	static final List<SitioPayload> sitios = new ArrayList<>();
	/** Quien enseña lo que contesta el servidor, y quien guía hasta un sitio: los pone el mapa, si está. */
	static Consumer<String> aviso = t -> {};
	static Consumer<SitioPayload> guia = s -> {};

	private GentePropia() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(GentePayload.TYPE, GentePayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MisAmigosPayload.TYPE, MisAmigosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PermisosPayload.TYPE, PermisosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AvisoMapaPayload.TYPE, AvisoMapaPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SitioPayload.TYPE, SitioPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PideGentePayload.TYPE, PideGentePayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SitioPayload.TYPE, SitioPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(GentePayload.TYPE, (g, contexto) -> gente = g);
		ClientPlayNetworking.registerGlobalReceiver(PermisosPayload.TYPE, (p, contexto) -> permisos = p);
		ClientPlayNetworking.registerGlobalReceiver(MisAmigosPayload.TYPE, (m, contexto) -> AmigosPropio.recibir(m));
		ClientPlayNetworking.registerGlobalReceiver(AvisoMapaPayload.TYPE, (a, contexto) -> {
			if (Minecraft.getInstance().gui.screen() instanceof AmigosPropio q) {
				q.decir(a.texto());
			} else {
				aviso.accept(a.texto());
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(SitioPayload.TYPE, (s, contexto) -> {
			if (s.guia()) {
				guia.accept(s);
				return;
			}
			sitios.removeIf(q -> q.quien().equals(s.quien()) && q.mundo() == s.mundo() && q.x() == s.x() && q.z() == s.z());
			sitios.addFirst(s);
			while (sitios.size() > CABEN) {
				sitios.removeLast();
			}
			aviso.accept(s.de() + (s.nombre().isEmpty() ? " te ha enviado un sitio" : " te ha enviado «" + s.nombre() + "»"));
		});
	}

	/** El que está ahí, o null. */
	static SitioPayload enviado(ResourceKey<Level> mundo, int x, int z) {
		return sitios.stream().filter(s -> s.mundo() == mundo && s.x() == x && s.z() == z).findFirst().orElse(null);
	}

	/** Lo mismo que le hayan enviado dos amigos es una sola marca. */
	static void quitar(ResourceKey<Level> mundo, int x, int z) {
		sitios.removeIf(s -> s.mundo() == mundo && s.x() == x && s.z() == z);
	}

	static void olvidar() {
		gente = NADIE;
		permisos = null;
		sitios.clear();
	}

	/** Si el servidor entiende estas peticiones. */
	static boolean disponible() {
		return Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(PideGentePayload.TYPE);
	}

	static void pedir(Que que, UUID quien, String busca) {
		if (disponible()) {
			ClientPlayNetworking.send(new PideGentePayload(que, quien, busca));
		}
	}

	/** @param quien el amigo, o null si es para todos */
	static void enviar(UUID quien, String nombre, ResourceKey<Level> mundo, int x, int y, int z) {
		if (disponible() && mundo != null) {
			ClientPlayNetworking.send(new SitioPayload(quien, "", nombre.length() > SitioPayload.LARGO ? nombre.substring(0, SitioPayload.LARGO) : nombre, mundo, x, y, z, false));
		}
	}

	static String nombre(SitioPayload s) {
		return s.nombre().isEmpty() ? "Sitio de " + s.de() : s.nombre();
	}
}
