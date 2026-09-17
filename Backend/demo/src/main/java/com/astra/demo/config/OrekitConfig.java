package com.astra.demo.config;

import jakarta.annotation.PostConstruct;

import org.orekit.data.DataContext;
import org.orekit.data.DataProvidersManager;
import org.orekit.data.DirectoryCrawler;

import org.springframework.stereotype.Component;

import java.io.File;

@Component
public class OrekitConfig {

    @PostConstruct
    public void initializeOrekit() {

        File orekitData = new File("src/main/resources/orekit-data");

        if (!orekitData.exists()) {
            throw new IllegalStateException(
                    "Orekit data directory not found: "
                            + orekitData.getAbsolutePath());
        }

        DataProvidersManager manager =
                DataContext.getDefault()
                        .getDataProvidersManager();

        manager.addProvider(
                new DirectoryCrawler(orekitData));

        System.out.println(
                "Orekit data loaded from: "
                        + orekitData.getAbsolutePath());
    }
}