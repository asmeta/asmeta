// like f4 but when all al false put one to true
asm simplechoose_f5
import StandardLibrary
	
signature:
    enum domain Letter = {AA, BB, CC, DD, EE}
	controlled myLetter: Letter -> Boolean

definitions:

	main rule r_Main =
		if not (myLetter(AA) or myLetter(BB) or myLetter(CC) or myLetter(DD) or myLetter(EE)) then
			par
				myLetter(AA) := true
				myLetter(BB) := true
				myLetter(CC) := true
				myLetter(DD) := true
				myLetter(EE) := true
			endpar
		else
			choose $i in Letter with myLetter($i) or $i = AA do
				myLetter($i) := false
		endif


default init s0:
	function myLetter($i in Letter) = true
