// like f3 but this can be executed by random and model checker
// in f3 some tests are infeasible
asm simplechoose_f4
import StandardLibrary
	
signature:
    enum domain Letter = {AA, BB, CC, DD, EE}
	controlled myLetter: Letter -> Boolean

definitions:

	main rule r_Main =
	    par
	    myLetter(AA) := true
		choose $i in Letter with myLetter($i) do
			if $i != AA then myLetter($i) := false endif
		endpar


default init s0:
	function myLetter($i in Letter) = true
