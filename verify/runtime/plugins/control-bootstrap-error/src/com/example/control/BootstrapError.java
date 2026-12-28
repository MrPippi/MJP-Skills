package com.example.control;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;

/** Negative control: fails in the bootstrapper, before the server has a plugin manager. */
@SuppressWarnings("UnstableApiUsage")
public final class BootstrapError implements PluginBootstrap {

    @Override
    public void bootstrap(BootstrapContext context) {
        throw new IllegalStateException("deliberate failure in the bootstrapper");
    }
}
