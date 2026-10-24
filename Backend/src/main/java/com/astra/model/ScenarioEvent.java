package com.astra.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "scenario_events")
@Getter
@Setter
@NoArgsConstructor
public class ScenarioEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String description;

    @Enumerated(EnumType.STRING)
    private ScenarioEventType type;

    // Parameters for the event's effect; which keys apply depends on the type
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "scenario_event_parameters", joinColumns = @JoinColumn(name = "event_id"))
    @MapKeyColumn(name = "parameter_name")
    @Column(name = "parameter_value")
    private Map<String, Double> parameters = new HashMap<>();

    @Enumerated(EnumType.STRING)
    private ScenarioTriggerType triggerType;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "scenario_event_trigger_parameters", joinColumns = @JoinColumn(name = "event_id"))
    @MapKeyColumn(name = "parameter_name")
    @Column(name = "parameter_value")
    private Map<String, Double> triggerParameters = new HashMap<>();
}
