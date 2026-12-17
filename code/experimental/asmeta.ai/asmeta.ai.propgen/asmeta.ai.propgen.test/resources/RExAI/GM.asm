asm GM

import ../StandardLibrary
import ../LTLLibrary

signature:
    enum domain Handle = {UP | DOWN}
    enum domain Door = {CLOSED | OPENING | OPEN | CLOSING}
    enum domain Gear = {EXTENDED | EXTENDING | RETRACTED | RETRACTING}
    monitored handle: Handle
    controlled door: Door
    controlled gear: Gear

definitions:
    main rule r_Main =
        if door = CLOSED then
            if (handle = UP and gear = EXTENDED) or
               (handle = DOWN and gear = RETRACTED) then
                door := OPENING
            endif
        else
            if door = OPENING then
                if (handle = UP and gear = RETRACTED) or
                   (handle = DOWN and gear = EXTENDED) then
                    door := CLOSING
                else
                    door := OPEN
                endif
            else
                if door = CLOSING then
                    if (handle = UP and gear = EXTENDED) or
                       (handle = DOWN and gear = RETRACTED) then
                        door := OPENING
                    else
                        door := CLOSED
                    endif
                else
                    if handle = UP then
                        if gear = EXTENDED or gear = EXTENDING then
                            gear := RETRACTING
                        else
                            if gear = RETRACTING then
                                gear := RETRACTED
                            else
                                door := CLOSING
                            endif
                        endif
                    else
                        if handle = DOWN then
                            if gear = RETRACTED or gear = RETRACTING then
                                gear := EXTENDING
                            else
                                if gear = EXTENDING then
                                    gear := EXTENDED
                                else
                                    door := CLOSING
                                endif
                            endif
                        endif
                    endif
                endif
            endif
        endif

default init s0:
    function door = CLOSED
    function gear = EXTENDED
