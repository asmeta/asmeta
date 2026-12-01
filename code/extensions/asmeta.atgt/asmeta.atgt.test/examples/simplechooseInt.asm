//

asm simplechooseInt
import StandardLibrary
	
signature:
    domain Answers subsetof Integer
    enum domain AdamsResponse = {LOW, RIGHT, HIGH}
	controlled response: AdamsResponse

definitions:

    domain Answers = {1:100}

	main rule r_Main =
		choose $i in Answers with $i != undef do
			if $i = 42	then
				response := RIGHT
			else if $i < 42 then
				response := LOW
			else
			    response := HIGH
			endif endif

default init s0:
