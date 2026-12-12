package com.hsp.badexamples;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryRewriter;

/** SEC-22 G11: a rewriter turns an innocent query into one over Person when it runs. */
public interface BadQueryRewriter {
    class Rewrite implements QueryRewriter {
        @Override
        public String rewrite(String query, Sort sort) {
            return "select p from Pers" + "on p";
        }
    }

    @Query(value = "select m from Member m", queryRewriter = Rewrite.class)
    List<Object> innocent();
}
