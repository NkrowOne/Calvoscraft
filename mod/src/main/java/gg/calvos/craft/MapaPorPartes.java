package gg.calvos.craft;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;

/**
 * Un mapa que se copia sin duplicar su contenido: la copia comparte las partes y cada una se duplica solo si después cambia.
 *
 * <p>El juego copia el mapa entero de la luz del mundo cada vez que se enciende o se apaga algo. Con jugadores repartidos
 * son varios megas cada vez y más de 200 cada segundo, casi la mitad de la memoria que gasta el servidor. Solo cubre lo
 * que usa la luz: consultar, poner, quitar y copiar.
 */
public final class MapaPorPartes<V> extends Long2ObjectOpenHashMap<V> {
	private static final int PARTES = 512;

	private final Long2ObjectOpenHashMap<V>[] partes;
	/** Las que ninguna copia comparte. */
	private final boolean[] propias = new boolean[PARTES];

	@SuppressWarnings("unchecked")
	public MapaPorPartes(Long2ObjectMap<V> inicial) {
		super(0);
		this.partes = new Long2ObjectOpenHashMap[PARTES];
		inicial.long2ObjectEntrySet().forEach(e -> this.put(e.getLongKey(), e.getValue()));
	}

	private MapaPorPartes(Long2ObjectOpenHashMap<V>[] partes) {
		super(0);
		this.partes = partes;
	}

	private static int cual(long clave) {
		return (int) (HashCommon.murmurHash3(clave) >>> 32) & PARTES - 1;
	}

	private Long2ObjectOpenHashMap<V> propia(int i) {
		if (!this.propias[i]) {
			Long2ObjectOpenHashMap<V> p = this.partes[i];
			this.partes[i] = p == null ? new Long2ObjectOpenHashMap<>() : p.clone();
			this.propias[i] = true;
		}
		return this.partes[i];
	}

	@Override
	public V get(long clave) {
		Long2ObjectOpenHashMap<V> p = this.partes[cual(clave)];
		return p == null ? null : p.get(clave);
	}

	@Override
	public boolean containsKey(long clave) {
		Long2ObjectOpenHashMap<V> p = this.partes[cual(clave)];
		return p != null && p.containsKey(clave);
	}

	@Override
	public V put(long clave, V valor) {
		return this.propia(cual(clave)).put(clave, valor);
	}

	@Override
	public V remove(long clave) {
		int i = cual(clave);
		return this.partes[i] == null || !this.partes[i].containsKey(clave) ? null : this.propia(i).remove(clave);
	}

	/** Desde aquí, lo que cambie en uno no se ve en el otro. */
	@Override
	public MapaPorPartes<V> clone() {
		Arrays.fill(this.propias, false);
		return new MapaPorPartes<>(this.partes.clone());
	}
}
