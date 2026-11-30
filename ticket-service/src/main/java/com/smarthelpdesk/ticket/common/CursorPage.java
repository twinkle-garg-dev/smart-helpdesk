package com.smarthelpdesk.ticket.common;

import java.util.List;
import java.util.function.Function;

/** List response from docs/API_SPEC.md: {"data": [...], "next_cursor": "..."}; next_cursor is null on the last page. */
public record CursorPage<T>(List<T> data, String nextCursor) {

    public <R> CursorPage<R> map(Function<? super T, ? extends R> mapper) {
        return new CursorPage<>(data.stream().<R>map(mapper).toList(), nextCursor);
    }
}
