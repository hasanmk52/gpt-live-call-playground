package com.example.gptlivecallplayground.context;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Keeps the order in which the user picked entries: repositories return them in arbitrary order. */
final class Ordered {
    private Ordered() {
    }

    /** Entities for the ids, in the given order, without duplicates; unknown ids are skipped. */
    static <T> List<T> byIds(List<Long> ids, List<T> found, Function<T, Long> idOf) {
        if (ids == null) {
            return new ArrayList<>();
        }
        Map<Long, T> byId = found.stream().collect(Collectors.toMap(idOf, e -> e, (a, b) -> a));
        List<T> result = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            T entity = byId.get(id);
            if (entity != null) {
                result.add(entity);
            }
        }
        return result;
    }
}
