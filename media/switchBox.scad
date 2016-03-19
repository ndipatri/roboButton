$fn=50;

module bottom() {
    color("Green") {
        translate([-40, -65, 0]) {
            cube([80, 130, 2]);
        }
    }
} 

module right_wall() {
    difference() {   
        union() {
            // wall
            translate([-40, 63, 2]) {
                color("Red") {
                    cube([80, 2, 30]);
                }
            }
            
            // AC-duct
            translate([-12, 64, 20]) {
                rotate([90,0,0]) {
                    translate([-10, -18, 0]) {
                        cube([20, 15, 12]);
                    }
                }            
            }
        }
        // AC-duct cut-outs
        union() {
            translate([-12,25,0]) {
                translate([0, 42, 24]) {
                    rotate([90,0,0]) {
                        color("Purple") {
                            cylinder(h=25, r=9);
                        }
                    }
                }
                translate([-10, 38, 17]) {
                    rotate([90,0,0]) {
                        color("Yellow") {
                            cube([20, 20, 23]);
                        }
                    }
                }  
                translate([-12, 33, 10]) {
                    rotate([0,90,0]) {
                        color("Green") {
                            cylinder(h=30, r=3);
                        }
                    }
                }   
            }
        }     
    }
}

module corner_column() {
    translate([38, 63, 2]) {
        color("Blue") {
            rotate([0, 0, 90]) {
                cylinder(h=30, r=2);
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
    translate([38, 63, 28]) {
        rotate([0, 0, 90]) {
            cylinder(h=4, r=3);
        }
    }
    
    // edge
    translate([40, 62.5, 28]) {
        rotate([0, 0, 90]) {
            cube([6,80,4]);
        }
    }
    
    // edge
    rotate([0,0,90]) {
        translate([40, -41.5, 28]) {
            rotate([0, 0, 90]) {
                cube([4,160,4]);
            }
        }   
    }
}

module top_clip() {
    // Side Clip
    color("Green") {
        translate([-16, 65, 23]) {
            rotate([90, 0, 0]) {
                cube([8, 12, 2]);
            }
        }
    } 
    difference() {
        color("Green") {
            translate([-12, 65, 24]) {
                rotate([90, 0, 0]) {
                    cylinder(h=2, r=9);
                }
            }
        }
        color("Blue") {
            translate([-22, 66, 35]) {
                rotate([90, 90, 0]) {
                    cube([8, 20, 8]);
                }
            }
        }                 
        color("Blue") {
            translate([-22, 66, 23]) {
                rotate([90, 90, 0]) {
                    cube([8, 20, 8]);
                }
            }
        } 
    } 
}

module top() {
    difference() { 
        union() {   

            top_clip();
            mirror([0,1,0]) {
                top_clip();
            }
            
            // Bezel so the top fits into the bottom nicely.
            difference() { 
                color("Purple") {
                    translate([-40, -65, 30]) {
                        cube([80, 130, 10]);
                    }
                }            
                                               
                // Lid Recess
                color("Blue") {
                    translate([0, 0, 38]) {
                        cylinder(h=3, r=24);
                    }      
                } 
                
                color("Red") {
                    translate([-36, -57, 27]) {
                        cube([72, 114, 6]);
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
        
        // Cutout for NeoPixel LED Ring
        color("Green") {
             translate([-19,-4,20]) {
                  cube([38, 8, 20]);
             }
        } 
        
        // NeoPixel Outer Ring
        color("Orange") {
            translate([0, 0, 35]) {
                 cylinder(h=6, r=22);
            }      
        }
        
        // NeoPixel Inner Ring
        color("Orange") {
            translate([0, 0, 32]) {
                 cylinder(h=6, r=10);
            }      
        }   
    }  
}

 

//////////////////////////////////////////////////////////////
// START RENDERING
//////////////////////////////////////////////////////////////

module topAndBottom() {
    difference() {
        union() {
            right_wall();
            mirror([0,1,0]) {
                right_wall();
            }
            // back
            translate([-38, -65, 2]) {
                rotate([0,0,90]) {
                    cube([128, 2, 30]);
                }
            }
            
            // front
            translate([40, -65, 2]) {
                rotate([0,0,90]) {
                    cube([128, 2, 30]);
                }
            }
            bottom();
                        
            // Bean standoffs
            difference() {
                color("Yellow") {
                    translate([26, -29, 2]) {
                        cylinder(h=30, r=4);
                    }
                    translate([26, 20, 2]) {
                        cylinder(h=30, r=4);
                    } 
                }   
                
                color("Orange") {
                    translate([26, -26, 11]) {
                        cylinder(h=30, r=1.5);
                    }
                    translate([26, 17, 11]) {
                        cylinder(h=30, r=1.5);
                    }        
                }              
            }
            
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
            
            translate([0,0,30]) {
                top();
            }
        }
        
        // Switch cut-out
        translate([15, 70, 16]) {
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
        
    
    }
}

module ledCap() {
    rotate([0,180,0]) {
        translate([0, 0, 2]) {
            // NeoPixel Cap
            difference() {  
                union() {
                     // Lid
                    color("Red") {
                        translate([0, 0, 51]) {
                             cylinder(h=6, r=23.5);
                        }      
                    }   
                    // Outer
                    color("Orange") {
                        translate([0, 0, 49]) {
                             cylinder(h=2, r=21);
                        }      
                    }
                }
                
                // Inner
                color("Purple") {
                    translate([0, 0, 41]) {
                         cylinder(h=14, r=19);
                    }      
                }
            }  
        }
    }
}

rotate([0,180,0]) {
    //top();
}
translate([0,0,5]) {
    //ledCap();
}

topAndBottom();

    



 





