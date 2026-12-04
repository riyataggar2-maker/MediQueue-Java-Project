package hospitalqueueproject;

import java.util.*;

/**
 * A simple Naive Bayes text classifier.
 * Learns which words are associated with each department from training
 * examples, then predicts the most likely department for new symptom text.
 */
public class SymptomClassifier {

    // wordCounts.get(department).get(word) = how many times word appeared in that department's training text
    private final Map<String, Map<String, Integer>> wordCounts = new HashMap<>();
    // total words seen per department
    private final Map<String, Integer> totalWordsPerClass = new HashMap<>();
    // how many training examples per department
    private final Map<String, Integer> classCounts = new HashMap<>();
    private final Set<String> vocabulary = new HashSet<>();
    private int totalExamples = 0;

    // ---------- Training ----------
    public void train(String text, String department) {
        String[] words = tokenize(text);

        classCounts.merge(department, 1, Integer::sum);
        totalExamples++;

        wordCounts.putIfAbsent(department, new HashMap<>());
        Map<String, Integer> counts = wordCounts.get(department);

        for (String word : words) {
            counts.merge(word, 1, Integer::sum);
            vocabulary.add(word);
        }
        totalWordsPerClass.merge(department, words.length, Integer::sum);
    }

    // Train on a bundle of labeled examples at once
    public void trainAll(Map<String, String> examples) {
        for (Map.Entry<String, String> entry : examples.entrySet()) {
            train(entry.getKey(), entry.getValue());
        }
    }
    public Set<String> getKnownDepartments() {
        return classCounts.keySet();
    }

    // ---------- Prediction ----------
    public String predict(String text) {
        if (totalExamples == 0) return null;

        String[] words = tokenize(text);
        String bestClass = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        for (String department : classCounts.keySet()) {
            double logProb = Math.log((double) classCounts.get(department) / totalExamples); // prior

            Map<String, Integer> counts = wordCounts.get(department);
            int totalWords = totalWordsPerClass.get(department);
            int vocabSize = vocabulary.size();

            for (String word : words) {
                int wordCount = counts.getOrDefault(word, 0);
                // Laplace smoothing so unseen words don't zero out the probability
                double wordProb = (wordCount + 1.0) / (totalWords + vocabSize);
                logProb += Math.log(wordProb);
            }

            if (logProb > bestScore) {
                bestScore = logProb;
                bestClass = department;
            }
        }
        return bestClass;
    }

    // Returns confidence (0 to 1) alongside the prediction, for display
    public Map.Entry<String, Double> predictWithConfidence(String text) {
        if (totalExamples == 0) return null;
        String[] words = tokenize(text);

        Map<String, Double> scores = new HashMap<>();
        for (String department : classCounts.keySet()) {
            double logProb = Math.log((double) classCounts.get(department) / totalExamples);
            Map<String, Integer> counts = wordCounts.get(department);
            int totalWords = totalWordsPerClass.get(department);
            int vocabSize = vocabulary.size();

            for (String word : words) {
                int wordCount = counts.getOrDefault(word, 0);
                double wordProb = (wordCount + 1.0) / (totalWords + vocabSize);
                logProb += Math.log(wordProb);
            }
            scores.put(department, logProb);
        }

        // Convert log scores to normalized probabilities (softmax-style)
        double maxLog = Collections.max(scores.values());
        double sumExp = 0;
        Map<String, Double> expScores = new HashMap<>();
        for (Map.Entry<String, Double> e : scores.entrySet()) {
            double exp = Math.exp(e.getValue() - maxLog);
            expScores.put(e.getKey(), exp);
            sumExp += exp;
        }

        String bestClass = null;
        double bestProb = -1;
        for (Map.Entry<String, Double> e : expScores.entrySet()) {
            double prob = e.getValue() / sumExp;
            if (prob > bestProb) {
                bestProb = prob;
                bestClass = e.getKey();
            }
        }
        return Map.entry(bestClass, bestProb);
    }

    private String[] tokenize(String text) {
        return text.toLowerCase()
                .replaceAll("[^a-z\\s]", "")
                .trim()
                .split("\\s+");
    }
}
