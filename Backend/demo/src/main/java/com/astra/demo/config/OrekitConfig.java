package com.astra.demo.config;

import java.io.File;

import org.orekit.data.DataContext;
import org.orekit.data.DataProvidersManager;
import org.orekit.data.DirectoryCrawler;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Component
public class OrekitConfig {

    @PostConstruct
    public void initializeOrekit() {

        File orekitData = new File("orekit-data");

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