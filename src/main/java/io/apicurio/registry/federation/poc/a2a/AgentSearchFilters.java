package io.apicurio.registry.federation.poc.a2a;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * Mirror of the registry's {@code io.apicurio.registry.a2a.rest.beans.AgentSearchFilters}.
 *
 * <p>In the real registry these fields become {@code SearchFilter.ofStructure(...)} entries
 * (for example {@code agent_card:skill:<id>}), which today only the Elasticsearch-backed search
 * services. On a SQL-backed peer those structured filters are not honoured yet
 * (#8058 / #8538), which is precisely why the coordinator must post-filter locally against these
 * same fields when a peer cannot apply them server-side (see fanout/LocalPostFilter).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AgentSearchFilters {

    private Map<String, Boolean> capabilities;
    private List<String> skills;
    private Map<String, String> labels;
    private List<String> inputModes;
    private List<String> outputModes;
    private List<String> protocolBindings;

    public Map<String, Boolean> getCapabilities() {
        return capabilities;
    }

    public void setCapabilities(Map<String, Boolean> capabilities) {
        this.capabilities = capabilities;
    }

    public List<String> getSkills() {
        return skills;
    }

    public void setSkills(List<String> skills) {
        this.skills = skills;
    }

    public Map<String, String> getLabels() {
        return labels;
    }

    public void setLabels(Map<String, String> labels) {
        this.labels = labels;
    }

    public List<String> getInputModes() {
        return inputModes;
    }

    public void setInputModes(List<String> inputModes) {
        this.inputModes = inputModes;
    }

    public List<String> getOutputModes() {
        return outputModes;
    }

    public void setOutputModes(List<String> outputModes) {
        this.outputModes = outputModes;
    }

    public List<String> getProtocolBindings() {
        return protocolBindings;
    }

    public void setProtocolBindings(List<String> protocolBindings) {
        this.protocolBindings = protocolBindings;
    }

    /**
     * @return true if any structured (non-text) filter is present. A pure text query needs no
     *         structured-filter capability from a peer; structured filters do.
     */
    public boolean hasStructuredFilters() {
        return notEmpty(skills) || notEmpty(inputModes) || notEmpty(outputModes)
                || notEmpty(protocolBindings)
                || (capabilities != null && !capabilities.isEmpty())
                || (labels != null && !labels.isEmpty());
    }

    private static boolean notEmpty(List<?> list) {
        return list != null && !list.isEmpty();
    }
}
