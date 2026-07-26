package io.apicurio.registry.federation.poc.a2a;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Mirror of the registry's {@code io.apicurio.registry.a2a.rest.beans.AgentSearchRequest}, the body
 * of {@code POST /.well-known/agents/search}. The coordinator sends this verbatim to peers that
 * advertise server-side structured search.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AgentSearchRequest {

    private static final int MAX_LIMIT = 500;

    private String query;
    private AgentSearchFilters filters;
    private int limit = 20;
    private int offset = 0;

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    public AgentSearchFilters getFilters() {
        return filters;
    }

    public void setFilters(AgentSearchFilters filters) {
        this.filters = filters;
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        this.limit = Math.max(1, Math.min(limit, MAX_LIMIT));
    }

    public int getOffset() {
        return offset;
    }

    public void setOffset(int offset) {
        this.offset = Math.max(0, offset);
    }

    /**
     * @return true if the request actually narrows results (a text query or any structured filter).
     *         A criteria-free request is just "list agents", which the public surface serves directly.
     */
    public boolean hasCriteria() {
        boolean hasQuery = query != null && !query.isBlank();
        return hasQuery || (filters != null && filters.hasStructuredFilters());
    }
}
