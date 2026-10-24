package com.astra.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "scenario_objectives")
@Getter
@Setter
@NoArgsConstructor
public class ScenarioObjective {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String description;

    @Enumerated(EnumType.STRING)
    private ScenarioObjectiveType type;

    // Parameters for the objective; which keys apply depends on the type
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "scenario_objective_parameters", joinColumns = @JoinColumn(name = "objective_id"))
    @MapKeyColumn(name = "parameter_name")
    @Column(name = "parameter_value")
    private Map<String, Double> parameters = new HashMap<>();
}
