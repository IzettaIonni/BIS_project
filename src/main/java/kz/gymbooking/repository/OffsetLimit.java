package kz.gymbooking.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Pageable over an arbitrary row offset (PageRequest only supports whole pages). */
final class OffsetLimit implements Pageable {

    private final int limit;
    private final long offset;

    private OffsetLimit(int limit, long offset) {
        this.limit = limit;
        this.offset = offset;
    }

    static Pageable of(int limit, int offset) {
        if (limit < 1 || offset < 0) {
            throw new IllegalArgumentException("limit must be >= 1 and offset >= 0");
        }
        return new OffsetLimit(limit, offset);
    }

    static <T> Page<T> toPage(org.springframework.data.domain.Page<T> page) {
        return new Page<>(page.getContent(), page.getTotalElements());
    }

    @Override public int getPageNumber() { return (int) (offset / limit); }
    @Override public int getPageSize() { return limit; }
    @Override public long getOffset() { return offset; }
    @Override public Sort getSort() { return Sort.unsorted(); }
    @Override public Pageable next() { return new OffsetLimit(limit, offset + limit); }
    @Override public Pageable previousOrFirst() { return new OffsetLimit(limit, Math.max(0, offset - limit)); }
    @Override public Pageable first() { return new OffsetLimit(limit, 0); }
    @Override public Pageable withPage(int pageNumber) { return new OffsetLimit(limit, (long) pageNumber * limit); }
    @Override public boolean hasPrevious() { return offset > 0; }
}
