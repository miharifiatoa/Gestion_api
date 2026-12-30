package org.solohotseApi.specification;

import org.springframework.data.jpa.domain.Specification;

public class AppSpecifications {

    public static <T> Specification<T> like(String field, String value) {
        return (root, q, cb) -> {
            if (value == null || value.isBlank()) return cb.conjunction();
            return cb.like(cb.lower(root.get(field)), "%" + value.toLowerCase() + "%");
        };
    }

    public static <T> Specification<T> likeJoin(String join, String field, String value) {
        return (root, q, cb) -> {
            if (value == null || value.isBlank()) return cb.conjunction();
            return cb.like(cb.lower(root.join(join).get(field)), "%" + value.toLowerCase() + "%");
        };
    }

    public static <T> Specification<T> likeDoubleJoin(String j1, String j2, String field, String value) {
        return (root, q, cb) -> {
            if (value == null || value.isBlank()) return cb.conjunction();
            return cb.like(cb.lower(root.join(j1).join(j2).get(field)), "%" + value.toLowerCase() + "%");
        };
    }
}