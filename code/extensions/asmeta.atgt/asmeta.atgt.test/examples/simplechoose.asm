// a simple choose with true guard and no branches inside
// RANDOM TEST GENERATION:
// with or without pick there is no difference in terms of coverage
// with shuffle it will change $i
// without shuffle it will choose always AA

asm simplechoose
import StandardLibrary
	
signature:
    enum domain Letter = {AA, BB, CC} 
	controlled myLetter: Letter
definitions:
	main rule r_Main =
		choose $i in Letter do
			myLetter := $i

default init s0:
