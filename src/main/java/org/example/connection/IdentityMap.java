package org.example.connection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Keeps one Java object for each entity type and database id within a unit of work. */
public final class IdentityMap {

    private final Map<Class<?>, Map<Integer, Object>> entities = new HashMap<>();
    private final Map<Class<?>, List<?>> completeLists = new HashMap<>();

    public <T> T get(Class<T> type, int id) {
        return type.cast(entities.getOrDefault(type, Map.of()).get(id));
    }

    public <T> T putIfAbsent(Class<T> type, int id, T entity) {
        Object existing = entities.computeIfAbsent(type, ignored -> new HashMap<>())
                .putIfAbsent(id, entity);
        return type.cast(existing == null ? entity : existing);
    }

    public <T> List<T> getAll(Class<T> type) {
        @SuppressWarnings("unchecked")
        List<T> list = (List<T>) completeLists.get(type);
        return list == null ? null : new ArrayList<>(list);
    }

    public boolean hasCompleteList(Class<?> type) {
        return completeLists.containsKey(type);
    }

    public <T> void putAll(Class<T> type, List<T> list) {
        completeLists.put(type, List.copyOf(list));
    }

    public void retainOnly(Class<?> type, Set<Integer> ids) {
        Map<Integer, Object> byId = entities.get(type);
        if (byId != null) {
            byId.keySet().retainAll(ids);
        }
    }

    public void clear(Class<?> type) {
        entities.remove(type);
        completeLists.remove(type);
    }

    public void clear() {
        entities.clear();
        completeLists.clear();
    }
}
