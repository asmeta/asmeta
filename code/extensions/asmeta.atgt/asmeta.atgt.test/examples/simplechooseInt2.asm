//

asm simplechooseInt2
import StandardLibrary
	
signature:
    domain Answers subsetof Integer
    enum domain AdamsResponse = {LOW, RIGHT, HIGH}
	controlled response: AdamsResponse

definitions:

    domain Answers = {1:4}

	main rule r_Main =
		choose $i in Answers with $i = 1 or $i = 2 do
			if $i = 1 then response := RIGHT endif

default init s0:
