import java.io.*;
import java.util.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;

/**
 * Main class for the Bayesian Network assignment.
 *
 * The program reads a network XML file name and queries from input.txt,
 * executes the requested algorithm for each query, and writes the answers
 * to output.txt in the exact format required by the assignment.
 */
public class Ex1 {

    /**
     * Program entry point.
     *
     * Expected files:
     * - input.txt in the current working directory.
     * - The XML network file whose name appears in the first line of input.txt.
     *
     * Output:
     * - output.txt in the current working directory.
     */
    public static void main(String[] args) {
        try (BufferedReader br = new BufferedReader(new FileReader("input.txt"));
             BufferedWriter bw = new BufferedWriter(new FileWriter("output.txt"))) {

            String xmlFile = br.readLine();
            if (xmlFile == null) {
                return;
            }

            BayesianNetwork network = new BayesianNetwork(xmlFile.trim());
            boolean wroteOutput = false;

            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }

                if (wroteOutput) {
                    bw.newLine();
                }
                bw.write(processQuery(line, network));
                wroteOutput = true;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Dispatches a query line to the correct algorithm.
     *
     * Supported query types:
     * - "reverse" for network reversal.
     * - Queries starting with "P(" for Variable Elimination.
     * - All other valid query lines are treated as Bayes Ball queries.
     */
    private static String processQuery(String line, BayesianNetwork network) {
        if (line.equals("reverse")) {
            return network.reverseNetwork();
        }
        if (line.startsWith("P(")) {
            return network.runVariableElimination(line);
        }
        return network.runBayesBall(line);
    }
}

/**
 * Represents a Bayesian Network.
 *
 * The class stores the variables, edges, CPTs, and implements:
 * - Bayes Ball for conditional independence queries.
 * - Variable Elimination for exact probability queries.
 * - Construction of an equivalent network with all edges reversed.
 */
class BayesianNetwork {
    private final LinkedHashMap<String, Node> nodes = new LinkedHashMap<>();

    /**
     * Builds a Bayesian Network from an XML file.
     *
     * The XML format is the one described in the assignment:
     * VARIABLE tags define variables and their outcomes,
     * and DEFINITION tags define parents and CPT values.
     */
    public BayesianNetwork(String xmlPath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document document = builder.parse(new File(xmlPath));
        document.getDocumentElement().normalize();

        // First pass: create all variables and store their possible outcomes.
        NodeList variables = document.getElementsByTagName("VARIABLE");
        for (int i = 0; i < variables.getLength(); i++) {
            Element variableElement = (Element) variables.item(i);
            String name = textOf(variableElement, "NAME");
            Node node = new Node(name);

            NodeList outcomes = variableElement.getElementsByTagName("OUTCOME");
            for (int j = 0; j < outcomes.getLength(); j++) {
                node.outcomes.add(outcomes.item(j).getTextContent().trim());
            }
            nodes.put(name, node);
        }

        // Second pass: connect parents to children and read CPT values.
        NodeList definitions = document.getElementsByTagName("DEFINITION");
        for (int i = 0; i < definitions.getLength(); i++) {
            Element definitionElement = (Element) definitions.item(i);
            Node node = nodes.get(textOf(definitionElement, "FOR"));

            NodeList givens = definitionElement.getElementsByTagName("GIVEN");
            for (int j = 0; j < givens.getLength(); j++) {
                Node parent = nodes.get(givens.item(j).getTextContent().trim());
                node.parents.add(parent);
                parent.children.add(node);
            }

            String tableText = textOf(definitionElement, "TABLE");
            for (String value : tableText.split("\\s+")) {
                if (!value.isEmpty()) {
                    node.cpt.add(Double.parseDouble(value));
                }
            }
        }
    }

    /**
     * Returns the trimmed text content of the first child element with the given tag name.
     */
    private static String textOf(Element element, String tagName) {
        return element.getElementsByTagName(tagName).item(0).getTextContent().trim();
    }

    /**
     * Runs a Bayes Ball query and returns "yes" if the variables are independent,
     * or "no" otherwise.
     */
    public String runBayesBall(String query) {
        String[] parts = query.split("\\|", -1);
        String[] queryVariables = parts[0].split("-");
        String start = queryVariables[0].trim();
        String target = queryVariables[1].trim();
        Set<String> evidence = parseBayesBallEvidence(parts.length > 1 ? parts[1] : "");

        return isIndependent(start, target, evidence) ? "yes" : "no";
    }

    /**
     * Extracts evidence variable names from a Bayes Ball query.
     *
     * The evidence values themselves are not needed for Bayes Ball;
     * only the observed variable names matter.
     */
    private Set<String> parseBayesBallEvidence(String evidencePart) {
        LinkedHashSet<String> evidence = new LinkedHashSet<>();
        if (evidencePart == null || evidencePart.trim().isEmpty()) {
            return evidence;
        }

        for (String token : evidencePart.split(",")) {
            token = token.trim();
            if (token.isEmpty()) {
                continue;
            }
            int eq = token.indexOf('=');
            evidence.add(eq >= 0 ? token.substring(0, eq).trim() : token);
        }
        return evidence;
    }

    /**
     * Performs the actual Bayes Ball graph traversal.
     *
     * A state is a pair of a variable and the direction from which the ball enters it.
     * If the traversal reaches the target variable, the variables are dependent.
     */
    private boolean isIndependent(String start, String target, Set<String> evidence) {
        if (start.equals(target)) {
            return false;
        }

        Set<String> ancestorsOfEvidence = ancestorsOf(evidence);
        Queue<State> queue = new ArrayDeque<>();
        Set<State> visited = new HashSet<>();

        // Start from both directions to cover all possible active trails.
        queue.add(new State(start, Direction.UP));
        queue.add(new State(start, Direction.DOWN));

        while (!queue.isEmpty()) {
            State state = queue.poll();
            if (!visited.add(state)) {
                continue;
            }

            if (state.variable.equals(target)) {
                return false;
            }

            Node node = nodes.get(state.variable);
            if (node == null) {
                continue;
            }

            boolean observed = evidence.contains(state.variable);

            if (state.direction == Direction.UP) {
                if (!observed) {
                    for (Node parent : node.parents) {
                        queue.add(new State(parent.name, Direction.UP));
                    }
                    for (Node child : node.children) {
                        queue.add(new State(child.name, Direction.DOWN));
                    }
                } else {
                    for (Node parent : node.parents) {
                        queue.add(new State(parent.name, Direction.UP));
                    }
                }
            } else {
                if (!observed) {
                    for (Node child : node.children) {
                        queue.add(new State(child.name, Direction.DOWN));
                    }
                }

                // A collider can pass information upward only if it or one of its descendants is observed.
                if (ancestorsOfEvidence.contains(state.variable)) {
                    for (Node parent : node.parents) {
                        queue.add(new State(parent.name, Direction.UP));
                    }
                }
            }
        }
        return true;
    }

    /**
     * Returns all ancestors of the given variables, including the variables themselves.
     */
    private Set<String> ancestorsOf(Set<String> variables) {
        LinkedHashSet<String> ancestors = new LinkedHashSet<>();
        ArrayDeque<String> queue = new ArrayDeque<>(variables);

        while (!queue.isEmpty()) {
            String variable = queue.poll();
            Node node = nodes.get(variable);
            if (node == null) {
                continue;
            }
            if (ancestors.add(variable)) {
                for (Node parent : node.parents) {
                    queue.add(parent.name);
                }
            }
        }
        return ancestors;
    }

    /**
     * Runs Variable Elimination for a probability query.
     *
     * The method also counts addition and multiplication operations according to
     * the assignment requirements.
     */
    public String runVariableElimination(String queryLine) {
        ParsedQuery query = ParsedQuery.parse(queryLine);

        // If the answer is already directly available in one CPT, return it immediately.
        String directAnswer = getDirectCptAnswer(query.queryVariable, query.queryValue, query.evidence);
        if (directAnswer != null) {
            return directAnswer;
        }

        OperationCounter counter = new OperationCounter();
        LinkedHashSet<String> relevantVariables = getRelevantVariables(query.queryVariable, query.evidence.keySet());
        ArrayList<Factor> factors = buildInitialFactors(relevantVariables, query.evidence);

        // Eliminate hidden variables in the exact order given in the input query.
        LinkedHashSet<String> eliminated = new LinkedHashSet<>();
        for (String hiddenVariable : query.eliminationOrder) {
            if (hiddenVariable.isEmpty() || hiddenVariable.equals(query.queryVariable) || query.evidence.containsKey(hiddenVariable)) {
                continue;
            }
            if (!relevantVariables.contains(hiddenVariable)) {
                continue;
            }
            eliminateVariable(hiddenVariable, factors, counter);
            eliminated.add(hiddenVariable);
        }

        // Remove any remaining non-query and non-evidence variables to avoid invalid final factors.
        for (String variable : relevantVariables) {
            if (!variable.equals(query.queryVariable)
                    && !query.evidence.containsKey(variable)
                    && !eliminated.contains(variable)
                    && appearsInAnyFactor(variable, factors)) {
                eliminateVariable(variable, factors, counter);
            }
        }

        if (factors.isEmpty()) {
            return String.format(Locale.US, "%.5f,%d,%d", 0.0, counter.additions, counter.multiplications);
        }

        // Join all remaining factors before normalization.
        sortFactors(factors);
        Factor result = factors.remove(0);
        while (!factors.isEmpty()) {
            Factor next = factors.remove(0);
            result = result.join(next, nodes);
            counter.multiplications += result.table.size();
        }

        // Make sure the final factor contains only the query variable.
        for (String variable : new ArrayList<>(result.vars)) {
            if (!variable.equals(query.queryVariable)) {
                int before = result.table.size();
                result = result.sumOut(variable, nodes);
                counter.additions += before - result.table.size();
            }
        }

        // Normalize the final factor. Additions are counted, divisions are not counted.
        double denominator = 0.0;
        for (double value : result.table.values()) {
            denominator += value;
        }
        if (result.table.size() > 1) {
            counter.additions += result.table.size() - 1;
        }

        LinkedHashMap<String, String> wantedAssignment = new LinkedHashMap<>();
        wantedAssignment.put(query.queryVariable, query.queryValue);
        double numerator = result.table.getOrDefault(wantedAssignment, 0.0);
        double probability = denominator == 0.0 ? 0.0 : numerator / denominator;

        return String.format(Locale.US, "%.5f,%d,%d", probability, counter.additions, counter.multiplications);
    }

    /**
     * Checks whether the query can be answered directly from the query variable CPT.
     *
     * This applies only when the evidence contains exactly all parents of the query variable
     * and no additional variables. In that case, no VE operations should be counted.
     */
    private String getDirectCptAnswer(String queryVariable, String queryValue, Map<String, String> evidence) {
        Node queryNode = nodes.get(queryVariable);
        if (queryNode == null) {
            return null;
        }

        if (evidence.size() != queryNode.parents.size()) {
            return null;
        }

        LinkedHashMap<String, String> assignment = new LinkedHashMap<>();
        for (Node parent : queryNode.parents) {
            String value = evidence.get(parent.name);
            if (value == null) {
                return null;
            }
            assignment.put(parent.name, value);
        }
        assignment.put(queryVariable, queryValue);

        double probability = queryNode.getProbability(assignment);
        return String.format(Locale.US, "%.5f,0,0", probability);
    }

    /**
     * Returns the variables that are relevant to a VE query.
     *
     * Only ancestors of the query variable and evidence variables are kept.
     * The returned order follows the XML variable order for deterministic behavior.
     */
    private LinkedHashSet<String> getRelevantVariables(String queryVariable, Set<String> evidenceVariables) {
        LinkedHashSet<String> seedVariables = new LinkedHashSet<>();
        seedVariables.add(queryVariable);
        seedVariables.addAll(evidenceVariables);

        Set<String> ancestorSet = ancestorsOf(seedVariables);
        LinkedHashSet<String> orderedRelevant = new LinkedHashSet<>();
        for (String variable : nodes.keySet()) {
            if (ancestorSet.contains(variable)) {
                orderedRelevant.add(variable);
            }
        }
        return orderedRelevant;
    }

    /**
     * Creates the initial factors from the original CPTs after applying evidence reductions.
     */
    private ArrayList<Factor> buildInitialFactors(Set<String> relevantVariables, Map<String, String> evidence) {
        ArrayList<Factor> factors = new ArrayList<>();
        for (String variable : nodes.keySet()) {
            if (!relevantVariables.contains(variable)) {
                continue;
            }
            Factor factor = new Factor(nodes.get(variable), evidence, nodes);
            if (factor.table.size() > 1) {
                factors.add(factor);
            }
        }
        return factors;
    }

    /**
     * Eliminates one hidden variable from the factor list.
     *
     * All factors containing the variable are joined first, and then the variable is summed out.
     */
    private void eliminateVariable(String variable, ArrayList<Factor> factors, OperationCounter counter) {
        ArrayList<Factor> factorsToJoin = new ArrayList<>();
        Iterator<Factor> iterator = factors.iterator();

        while (iterator.hasNext()) {
            Factor factor = iterator.next();
            if (factor.vars.contains(variable)) {
                factorsToJoin.add(factor);
                iterator.remove();
            }
        }

        if (factorsToJoin.isEmpty()) {
            return;
        }

        sortFactors(factorsToJoin);
        Factor joined = factorsToJoin.remove(0);
        while (!factorsToJoin.isEmpty()) {
            Factor next = factorsToJoin.remove(0);
            joined = joined.join(next, nodes);
            counter.multiplications += joined.table.size();
        }

        int beforeSumOut = joined.table.size();
        Factor summed = joined.sumOut(variable, nodes);
        counter.additions += beforeSumOut - summed.table.size();

        if (summed.table.size() > 1) {
            factors.add(summed);
        }
    }

    /**
     * Returns true if the variable appears in at least one current factor.
     */
    private boolean appearsInAnyFactor(String variable, List<Factor> factors) {
        for (Factor factor : factors) {
            if (factor.vars.contains(variable)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Sorts factors by table size, and then by the ASCII sum of variable names.
     */
    private void sortFactors(List<Factor> factors) {
        factors.sort((first, second) -> {
            int sizeCompare = Integer.compare(first.table.size(), second.table.size());
            if (sizeCompare != 0) {
                return sizeCompare;
            }
            return Integer.compare(first.asciiSum, second.asciiSum);
        });
    }

    /**
     * Builds an equivalent Bayesian Network where all original edges are reversed.
     *
     * The original network is not modified. The reversed CPTs are computed from
     * the joint distribution represented by the original network.
     */
    public String reverseNetwork() {
        StringBuilder output = new StringBuilder();
        output.append("<NETWORK>\n");

        // Variable declarations keep the original XML order.
        ArrayList<Node> originalOrder = new ArrayList<>(nodes.values());
        for (Node node : originalOrder) {
            output.append("<VARIABLE>\n");
            output.append("<NAME>").append(node.name).append("</NAME>\n");
            for (String outcome : node.outcomes) {
                output.append("<OUTCOME>").append(outcome).append("</OUTCOME>\n");
            }
            output.append("</VARIABLE>\n\n");
        }

        // Definitions are written in a valid topological order for the reversed graph.
        ArrayList<Node> definitionOrder = reversedTopologicalOrder();
        for (int i = 0; i < definitionOrder.size(); i++) {
            Node node = definitionOrder.get(i);
            output.append("<DEFINITION>\n");
            output.append("<FOR>").append(node.name).append("</FOR>\n");

            ArrayList<Node> reversedParents = new ArrayList<>(node.children);
            for (Node parent : reversedParents) {
                output.append("<GIVEN>").append(parent.name).append("</GIVEN>\n");
            }

            ArrayList<String> values = new ArrayList<>();
            generateReversedCptValues(node, reversedParents, 0, new LinkedHashMap<>(), values);
            output.append("<TABLE>").append(String.join(" ", values)).append("</TABLE>\n");
            output.append("</DEFINITION>");

            if (i < definitionOrder.size() - 1) {
                output.append("\n\n");
            } else {
                output.append("\n");
            }
        }

        output.append("</NETWORK>");
        return output.toString();
    }

    /**
     * Computes a topological order for the reversed graph.
     *
     * In the reversed graph, the original children become parents.
     */
    private ArrayList<Node> reversedTopologicalOrder() {
        LinkedHashMap<String, Integer> remainingReversedParents = new LinkedHashMap<>();
        for (Node node : nodes.values()) {
            remainingReversedParents.put(node.name, node.children.size());
        }

        ArrayDeque<Node> queue = new ArrayDeque<>();
        for (Node node : nodes.values()) {
            if (remainingReversedParents.get(node.name) == 0) {
                queue.add(node);
            }
        }

        ArrayList<Node> order = new ArrayList<>();
        HashSet<String> processed = new HashSet<>();

        while (!queue.isEmpty()) {
            Node node = queue.poll();
            if (!processed.add(node.name)) {
                continue;
            }
            order.add(node);

            for (int i = node.parents.size() - 1; i >= 0; i--) {
                Node originalParent = node.parents.get(i);
                int remaining = remainingReversedParents.get(originalParent.name) - 1;
                remainingReversedParents.put(originalParent.name, remaining);
                if (remaining == 0) {
                    queue.add(originalParent);
                }
            }
        }

        for (Node node : nodes.values()) {
            if (!processed.contains(node.name)) {
                order.add(node);
            }
        }
        return order;
    }

    /**
     * Generates CPT values for one node in the reversed network.
     *
     * The order follows the assignment requirement:
     * parent outcomes first, and then the target variable outcomes.
     */
    private void generateReversedCptValues(Node target,
                                           List<Node> reversedParents,
                                           int parentIndex,
                                           LinkedHashMap<String, String> evidence,
                                           ArrayList<String> values) {
        if (parentIndex == reversedParents.size()) {
            for (String targetValue : target.outcomes) {
                double probability = conditionalProbabilityByEnumeration(target.name, targetValue, evidence);
                values.add(String.format(Locale.US, "%.5f", probability));
            }
            return;
        }

        Node parent = reversedParents.get(parentIndex);
        for (String outcome : parent.outcomes) {
            evidence.put(parent.name, outcome);
            generateReversedCptValues(target, reversedParents, parentIndex + 1, evidence, values);
        }
        evidence.remove(parent.name);
    }

    /**
     * Computes P(queryVariable=queryValue | evidence) by full enumeration.
     *
     * This method is used for reverse-network CPT construction, where operation counts
     * are not required by the output format.
     */
    private double conditionalProbabilityByEnumeration(String queryVariable,
                                                       String queryValue,
                                                       Map<String, String> evidence) {
        LinkedHashMap<String, String> denominatorFixed = new LinkedHashMap<>(evidence);
        LinkedHashMap<String, String> numeratorFixed = new LinkedHashMap<>(evidence);
        numeratorFixed.put(queryVariable, queryValue);

        ArrayList<Node> variableOrder = new ArrayList<>(nodes.values());
        double denominator = enumerateJointSum(variableOrder, 0, denominatorFixed, new LinkedHashMap<>());
        double numerator = enumerateJointSum(variableOrder, 0, numeratorFixed, new LinkedHashMap<>());

        return denominator == 0.0 ? 0.0 : numerator / denominator;
    }

    /**
     * Recursively sums joint probabilities over all variables that are not fixed.
     */
    private double enumerateJointSum(List<Node> variableOrder,
                                     int index,
                                     Map<String, String> fixedValues,
                                     LinkedHashMap<String, String> assignment) {
        if (index == variableOrder.size()) {
            return jointProbability(assignment);
        }

        Node node = variableOrder.get(index);
        String fixedValue = fixedValues.get(node.name);
        double sum = 0.0;

        if (fixedValue != null) {
            assignment.put(node.name, fixedValue);
            sum += enumerateJointSum(variableOrder, index + 1, fixedValues, assignment);
            assignment.remove(node.name);
        } else {
            for (String outcome : node.outcomes) {
                assignment.put(node.name, outcome);
                sum += enumerateJointSum(variableOrder, index + 1, fixedValues, assignment);
            }
            assignment.remove(node.name);
        }
        return sum;
    }

    /**
     * Computes the joint probability of a complete assignment.
     */
    private double jointProbability(Map<String, String> assignment) {
        double probability = 1.0;
        for (Node node : nodes.values()) {
            probability *= node.getProbability(assignment);
        }
        return probability;
    }
}

/**
 * Represents one variable in the Bayesian Network.
 */
class Node {
    final String name;
    final ArrayList<String> outcomes = new ArrayList<>();
    final ArrayList<Node> parents = new ArrayList<>();
    final ArrayList<Node> children = new ArrayList<>();
    final ArrayList<Double> cpt = new ArrayList<>();

    Node(String name) {
        this.name = name;
    }

    /**
     * Returns the CPT probability for a complete assignment over this node and its parents.
     *
     * CPT indexing follows the required order: parent values first, then this node value.
     */
    double getProbability(Map<String, String> assignment) {
        int index = 0;
        int multiplier = outcomes.size();

        String nodeValue = assignment.get(name);
        index += outcomes.indexOf(nodeValue);

        for (int i = parents.size() - 1; i >= 0; i--) {
            Node parent = parents.get(i);
            String parentValue = assignment.get(parent.name);
            index += parent.outcomes.indexOf(parentValue) * multiplier;
            multiplier *= parent.outcomes.size();
        }
        return cpt.get(index);
    }
}

/**
 * Represents a factor used by the Variable Elimination algorithm.
 */
class Factor {
    final ArrayList<String> vars = new ArrayList<>();
    final LinkedHashMap<LinkedHashMap<String, String>, Double> table = new LinkedHashMap<>();
    int asciiSum = 0;

    /**
     * Creates an initial factor from one node CPT after applying the evidence.
     */
    Factor(Node node, Map<String, String> evidence, Map<String, Node> allNodes) {
        ArrayList<String> scope = new ArrayList<>();
        for (Node parent : node.parents) {
            scope.add(parent.name);
        }
        scope.add(node.name);

        for (String variable : scope) {
            if (!evidence.containsKey(variable) && !vars.contains(variable)) {
                vars.add(variable);
            }
        }

        fillTable(node, evidence, scope, 0, new LinkedHashMap<>(), allNodes);
        recomputeAsciiSum();
    }

    private Factor() {
    }

    /**
     * Recursively fills the factor table according to the node CPT and current evidence.
     */
    private void fillTable(Node node,
                           Map<String, String> evidence,
                           List<String> scope,
                           int index,
                           LinkedHashMap<String, String> currentAssignment,
                           Map<String, Node> allNodes) {
        if (index == scope.size()) {
            LinkedHashMap<String, String> key = new LinkedHashMap<>();
            for (String variable : vars) {
                key.put(variable, currentAssignment.get(variable));
            }
            table.put(key, node.getProbability(currentAssignment));
            return;
        }

        String variable = scope.get(index);
        String evidenceValue = evidence.get(variable);
        if (evidenceValue != null) {
            currentAssignment.put(variable, evidenceValue);
            fillTable(node, evidence, scope, index + 1, currentAssignment, allNodes);
            currentAssignment.remove(variable);
            return;
        }

        Node variableNode = allNodes.get(variable);
        for (String outcome : variableNode.outcomes) {
            currentAssignment.put(variable, outcome);
            fillTable(node, evidence, scope, index + 1, currentAssignment, allNodes);
        }
        currentAssignment.remove(variable);
    }

    /**
     * Joins this factor with another compatible factor.
     */
    Factor join(Factor other, Map<String, Node> allNodes) {
        Factor result = new Factor();
        result.vars.addAll(this.vars);
        for (String variable : other.vars) {
            if (!result.vars.contains(variable)) {
                result.vars.add(variable);
            }
        }

        for (Map.Entry<LinkedHashMap<String, String>, Double> firstEntry : this.table.entrySet()) {
            for (Map.Entry<LinkedHashMap<String, String>, Double> secondEntry : other.table.entrySet()) {
                if (compatible(firstEntry.getKey(), secondEntry.getKey())) {
                    LinkedHashMap<String, String> joinedAssignment = new LinkedHashMap<>();
                    for (String variable : result.vars) {
                        if (firstEntry.getKey().containsKey(variable)) {
                            joinedAssignment.put(variable, firstEntry.getKey().get(variable));
                        } else {
                            joinedAssignment.put(variable, secondEntry.getKey().get(variable));
                        }
                    }
                    result.table.put(joinedAssignment, firstEntry.getValue() * secondEntry.getValue());
                }
            }
        }

        result.recomputeAsciiSum();
        return result;
    }

    /**
     * Eliminates one variable from the factor by summing over all of its values.
     */
    Factor sumOut(String variable, Map<String, Node> allNodes) {
        Factor result = new Factor();
        for (String currentVariable : this.vars) {
            if (!currentVariable.equals(variable)) {
                result.vars.add(currentVariable);
            }
        }

        for (Map.Entry<LinkedHashMap<String, String>, Double> entry : this.table.entrySet()) {
            LinkedHashMap<String, String> reducedAssignment = new LinkedHashMap<>();
            for (String currentVariable : result.vars) {
                reducedAssignment.put(currentVariable, entry.getKey().get(currentVariable));
            }
            result.table.put(reducedAssignment,
                    result.table.getOrDefault(reducedAssignment, 0.0) + entry.getValue());
        }

        result.recomputeAsciiSum();
        return result;
    }

    /**
     * Checks whether two factor assignments agree on all shared variables.
     */
    private boolean compatible(Map<String, String> first, Map<String, String> second) {
        for (String variable : first.keySet()) {
            if (second.containsKey(variable) && !Objects.equals(first.get(variable), second.get(variable))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Recomputes the ASCII sum used for deterministic factor sorting.
     */
    private void recomputeAsciiSum() {
        asciiSum = 0;
        for (String variable : vars) {
            for (int i = 0; i < variable.length(); i++) {
                asciiSum += variable.charAt(i);
            }
        }
    }
}

/**
 * Parsed representation of a Variable Elimination query.
 */
class ParsedQuery {
    final String queryVariable;
    final String queryValue;
    final LinkedHashMap<String, String> evidence;
    final ArrayList<String> eliminationOrder;

    private ParsedQuery(String queryVariable,
                        String queryValue,
                        LinkedHashMap<String, String> evidence,
                        ArrayList<String> eliminationOrder) {
        this.queryVariable = queryVariable;
        this.queryValue = queryValue;
        this.evidence = evidence;
        this.eliminationOrder = eliminationOrder;
    }

    /**
     * Parses a query of the form:
     * P(Q=q|E1=e1,E2=e2) H1-H2-...-Hk
     */
    static ParsedQuery parse(String queryLine) {
        int closingParenthesis = queryLine.indexOf(')');
        String probabilityPart = queryLine.substring(2, closingParenthesis);
        String eliminationPart = queryLine.substring(closingParenthesis + 1).trim();

        String[] probabilitySplit = probabilityPart.split("\\|", -1);
        String[] queryAssignment = probabilitySplit[0].split("=");
        String queryVariable = queryAssignment[0].trim();
        String queryValue = queryAssignment[1].trim();

        LinkedHashMap<String, String> evidence = new LinkedHashMap<>();
        if (probabilitySplit.length > 1 && !probabilitySplit[1].trim().isEmpty()) {
            for (String token : probabilitySplit[1].split(",")) {
                String[] assignment = token.split("=");
                evidence.put(assignment[0].trim(), assignment[1].trim());
            }
        }

        ArrayList<String> eliminationOrder = new ArrayList<>();
        if (!eliminationPart.isEmpty()) {
            for (String variable : eliminationPart.split("-")) {
                String trimmedVariable = variable.trim();
                if (!trimmedVariable.isEmpty()) {
                    eliminationOrder.add(trimmedVariable);
                }
            }
        }

        return new ParsedQuery(queryVariable, queryValue, evidence, eliminationOrder);
    }
}

/**
 * Stores operation counts for Variable Elimination.
 */
class OperationCounter {
    int additions = 0;
    int multiplications = 0;
}

/**
 * Direction from which a Bayes Ball state enters a variable.
 */
enum Direction {
    UP,
    DOWN
}

/**
 * Represents one state in the Bayes Ball traversal.
 */
class State {
    final String variable;
    final Direction direction;

    State(String variable, Direction direction) {
        this.variable = variable;
        this.direction = direction;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof State)) {
            return false;
        }
        State state = (State) other;
        return variable.equals(state.variable) && direction == state.direction;
    }

    @Override
    public int hashCode() {
        return Objects.hash(variable, direction);
    }
}
