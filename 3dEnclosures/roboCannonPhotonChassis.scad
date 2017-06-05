use <Threaded/Thread_Library.scad>

$fn=75;

module bottom() {
    color("Green") {
        translate([-40, -65, 0]) {
            cube([80, 130, 2]);
        }
    }
} 

module right_wall() {
    translate([-40, 63, 2]) {
        color("Red") {
            cube([80, 2, 40]);
        }
    }
}

module left_wall() {
    // wall
    translate([-40, 63, 2]) {
        color("Red") {
            cube([80, 2, 40]);
        }
    }
}

module corner_column() {
    translate([38, 63, 2]) {
        color("Blue") {
            rotate([0, 0, 90]) {
                cylinder(h=40, r=2);
            }
        }
    }
}

module corner_bevel() {
    translate([42, 59, -5]) {
        rotate([0, 0, 45]) {
            cube([5, 20, 152]);
        }
    }
}


module top_bezel_corner() {
    // corner-column
    translate([38, 63, 24]) {
        rotate([0, 0, 90]) {
            cylinder(h=8, r=3);
        }
    }
    
    // edge
    translate([40, 62.5, 24]) {
        rotate([0, 0, 90]) {
            cube([6,80,8]);
        }
    }
    
    // edge
    rotate([0,0,90]) {
        translate([40, -41.5, 24]) {
            rotate([0, 0, 90]) {
                cube([4,160,8]);
            }
        }   
    }
}

//////////////////////////////////////////////////////////////
// START RENDERING
//////////////////////////////////////////////////////////////

module body() {
    difference() {
        union() {
            right_wall();
            mirror([0,1,0]) {
                left_wall();
            }
            // back
            translate([-38, -65, 2]) {
                rotate([0,0,90]) {
                    cube([128, 2, 40]);
                }
            }
            
            // front
            translate([40, -65, 2]) {
                rotate([0,0,90]) {
                    cube([128, 2, 40]);
                }
            }
            bottom();
                       
            corner_column();
            mirror([0,1,0]) {
                corner_column();
            }
            mirror([1,0,0]) {
                corner_column();
                mirror([0,1,0]) {
                    corner_column();
                }
            }          
        }
       
        // lock rail left
        translate([-39, -63, 35]) {
            cube([2, 124, 3]);
        } 
    
        // lock rail right
        translate([37, -63, 35]) {
            cube([2, 124, 3]);
        }        
       
        // Toggle cut-out
        translate([0, 70, 11]) {
            rotate([90, 90, 0]) {
                cylinder(h=10, r=4);
            }
        } 
            
        // Switch cut-out
        translate([0, 70, 28]) {
            rotate([90, 90, 0]) {
                cylinder(h=10, r=4);
            }
        }
        
        corner_bevel();
        mirror([0,1,0]) {
            corner_bevel();
        }
        mirror([1,0,0]) {
            corner_bevel();
            mirror([0,1,0]) {
                corner_bevel();
            }
        }
        
        // top slide cutout
        translate([-38, -68, 35]) {
            rotate([0,0,0]) {
                cube([76, 10, 10]);
            }
        }
    }
}

module mount() {
    color("Green") {
        translate([-27, -65, -50]) {
            difference() {
                cube([55, 130, 27]);
                rotate([90, 0, 0]) {
                    translate([27.5, 0, -140]) {
                        cylinder(h=150, r=24.25);
                    }
                }
            }    
        }
    }
} 

module top() {
    difference() { 
        union() {   
            
            // Bezel so the top fits into the bottom nicely.
            difference() { 
                color("Purple") {
                    translate([-40, -65, 25]) {
                        cube([80, 130, 15]);
                    }
                }            
                
                color("Red") {
                    translate([-36, -57, 17]) {
                        cube([72, 114, 16]);
                    }
                }   
                
                top_bezel_corner();
                mirror([0,1,0]) {
                    top_bezel_corner();
                }
                mirror([1,0,0]) {
                    top_bezel_corner();
                    mirror([0,1,0]) {
                        top_bezel_corner();
                    }
                }   
         
                corner_bevel();
                mirror([0,1,0]) {
                    corner_bevel();
                }
                mirror([1,0,0]) {
                    corner_bevel();
                    mirror([0,1,0]) {
                        corner_bevel();
                    }
                }       
            }           
        }
    }  
}

module lightCapLid() {
    
    difference() {
        union() {
            difference() {     
          
                // body
                cylinder(h=10, r=32);
        
                 // female threads
                trapezoidThread(
                    length=13, 		
                    pitch=3, 			
                    pitchRadius=29, 	
                    threadHeightToPitch=0.5,
                    profileRatio=0.5, 
                    threadAngle=20,			
                    RH=true, 				
                    clearance=0.1, 			
                    backlash=0.1, 			
                    stepsPerTurn=24,			
                    showVertices=false);   
        
                // cutout
                translate([0,0,-5]) {
                    cylinder(h=30, r=28);
                }  
            }
            
            // cover
            cylinder(h=1, r=32);  
            
            // cable passthrough tube
            cylinder(h=19, r=10); 
        }
        
        // cable passthrough cutout
        translate([0,0,-5]) {
            cylinder(h=30, r=8);
        }  
    }      
}

module lightCapBody() {
    difference() {
        union() {
             // lower male threads
            translate([0,0,-23]) {
                trapezoidThread(
                    length=10, 		
                    pitch=3, 			
                    pitchRadius=28, 	
                    threadHeightToPitch=0.5,
                    profileRatio=0.5, 
                    threadAngle=20,			
                    RH=true, 				
                    clearance=0.1, 			
                    backlash=0.1, 			
                    stepsPerTurn=24,			
                    showVertices=false);   
            }              
        }
        
        // body cutout
        translate([0,0,-16]) {
            cylinder(h=50, r=19);
        }        
       
        // cable passthrough
        translate([0,0,-30]) {
            cylinder(h=50, r=13);
        }
        
        // LED cutout
        translate([0,0,-40]) {
            cylinder(h=23, r=24);
        }          
    }
}

translate([0, 0, 10]) {
    body();
}
//mount();




// top
//difference() {
//    union() {
//        translate([0,0,20]) {
//            difference() {
//                top();
//                
//                translate([0,0,1]) {
//                    cylinder(h=40, r=19);
//                }          
//            }
//        }
//        
//        // lock rail left
//        translate([-38.5, -60, 46]) {
//            cube([2, 100, 2]);
//        } 
//        
//        // lock rail right
//        translate([36.5, -60, 46]) {
//            cube([2, 100, 2]);
//        } 
//        
//        color("Yellow") {
//            rotate([180, 0, 0]) {
//                translate([0,0,-47]) {
//                    lightCapBody();
//                }
//            }
//        }
//    }
//        
//    translate([-5, -24, 33]) {
//        cube([10, 48, 40]);
//    }   
//
//    translate([-33, 44, 12]) {
//        cube([66, 60, 40]);
//    }  
//
//}
//



    

//color("Green") {
//    rotate([180, 0, 0]) {
//        translate([0,0,-71]) {
//            lightCapLid();
//        }
//    }
//}
//

    



 





