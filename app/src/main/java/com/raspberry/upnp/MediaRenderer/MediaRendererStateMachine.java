package com.raspberry.upnp.MediaRenderer;

import org.jupnp.support.avtransport.impl.AVTransportStateMachine;
import org.jupnp.util.statemachine.States;

@States({
        MediaRendererNoMedia.class,
        MediaRendererStopped.class,
        MediaRendererPlaying.class,
        MediaRendererPausedPlay.class
})
public interface MediaRendererStateMachine extends AVTransportStateMachine{}
